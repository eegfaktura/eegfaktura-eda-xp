package at.energydash.stream

import org.apache.pekko.actor.typed.{ActorRef, ActorSystem}
import org.apache.pekko.stream.connectors.mqtt.scaladsl.{MqttSink, MqttSource}
import org.apache.pekko.stream.connectors.mqtt.{MqttConnectionSettings, MqttMessage, MqttQoS, MqttSubscriptions}
import org.apache.pekko.stream.scaladsl.{Flow, RestartSink, RestartSource, Sink, Source}
import org.apache.pekko.stream.typed.scaladsl.ActorFlow
import org.apache.pekko.stream.{ActorAttributes, RestartSettings, Supervision}
import org.apache.pekko.util.{ByteString, Timeout}
import org.apache.pekko.{Done, NotUsed}
import at.energydash.actors.ConversationEntity.{InitConversation, InitDone}
import at.energydash.actors._
import at.energydash.config.Config
import at.energydash.domain.eda.MessageHelper.EDAMessageCodeToProcessCode
import at.energydash.domain.{DefaultEbMsMessage, EbMsMessage}
import at.energydash.logging.{LogFields, LogText}
import at.energydash.mqtt.path.MqttPaths
import io.circe.generic.auto._
import io.circe.parser.decode
import io.circe.syntax._
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.slf4j.{Logger, LoggerFactory}

import scala.collection.mutable
import scala.concurrent.duration.DurationInt
import scala.concurrent.{ExecutionContextExecutor, Future, Promise}

class MqttRequestStream(tenantService: ActorRef[EdaCommand],
                        messageTransformer: ActorRef[PrepareMessageActor.Command[PrepareMessageActor.PrepareMessageResult]],
                        //                        messageStore: ActorRef[MessageStorage.Command[MessageStorage.AddMessageResult]],
                        conversationEntity: ActorRef[EdaCommand])
                       (implicit system: ActorSystem[_]) extends MqttPaths {

  import at.energydash.domain.JsonImplicit._

  implicit val timeout: Timeout = Timeout(3.seconds)
  implicit val ec: ExecutionContextExecutor = system.executionContext
  val logger: Logger = LoggerFactory.getLogger(this.getClass)

  private case class MqttException(errorMsg: MqttMessage, s: String = "", cause: Option[Throwable] = None) extends RuntimeException(s) {
    cause.foreach(initCause)
  }

  private val decodingFlow: Flow[Either[io.circe.Error, EbMsMessage], EbMsMessage, NotUsed] = {
    Flow.fromFunction {
      case Right(m) => m
      case Left(error) => throw MqttException(
        MqttMessage(s"${Config.errorTopic}",
          ByteString(DefaultEbMsMessage.Error("Parse Payload", Some(error.getMessage)).asJson.toString())), LogText.decodeError(error))
    }
  }

  private val prepareMessageFlow: Flow[EbMsMessage, EbMsMessage, NotUsed] =
    ActorFlow.ask(messageTransformer)((m: EbMsMessage, replyTo: ActorRef[PrepareMessageActor.CommandReply]) =>
      PrepareMessageActor.PrepareMessage(m, replyTo)
    ).collect {
      case PrepareMessageActor.Prepared(message) =>
        message
    }

  // Store the conversation BEFORE sending (platform#111 ca6): if the send times out on our side
  // but Ponton accepted the message, later answers still find their request and get ecId, meter
  // and consent end merged. ConversationEntity replies before the insert completes, so a slow or
  // failing DB neither delays nor blocks the send. A request that is then not sent (unknown label,
  // send error) leaves a conversation row behind; it is never matched by an answer.
  private val storeMessageFlow: Flow[EbMsMessage, EbMsMessage, NotUsed] =
    ActorFlow.ask(conversationEntity)(InitConversation).collect {
      case InitDone(message) => message
    }

  private val responseFlow: Flow[EbMsMessage, MqttMessage, NotUsed] =
    Flow[EbMsMessage].map { m =>
      MqttMessage(
        edaReqResPath(m.sender, EDAMessageCodeToProcessCode(m.messageCode).toString),
        ByteString(m.asJson.toString()))
    }

  /**
   * Runs `body` with the tenant (sender) and EDA ConversationId of the request in the MDC, when it decoded; the
   * encoder writes the sender as `tenant.id` only in the shape of a tenant.
   */
  private def withRequest[T](request: Option[EbMsMessage])(body: => T): T =
    LogFields.withMdc(
      LogFields.TenantId -> request.map(_.sender),
      LogFields.ConversationId -> request.map(_.conversationId))(body)

  /**
   * Drops a request the broker delivers a second time after a lost connection (platform#323): it would go to the grid
   * operator as a new one. The backend gives every request a `requestId` of its own; one without passes. Only the last
   * ids are kept, in memory: they outlive the source's restarts, not a restart of the service.
   */
  private def skipRepeated: Flow[Either[io.circe.Error, EbMsMessage], Either[io.circe.Error, EbMsMessage], NotUsed] =
    Flow[Either[io.circe.Error, EbMsMessage]].statefulMapConcat { () =>
      val seen = mutable.LinkedHashSet.empty[String]
      request => request match {
        case Right(m) if m.requestId.exists(seen.contains) =>
          withRequest(Some(m))(logger.warn("Skip a request that was delivered twice: {}, request id {}",
            m.messageCode, m.requestId.mkString))
          Nil
        case _ =>
          request.toOption.flatMap(_.requestId).filter(_.nonEmpty).foreach(seen.add)
          if (seen.size > MqttRequestStream.RememberedRequests) seen.remove(seen.head)
          List(request)
      }
    }

  // decoded once: for the stream and for the fields of its error lines
  private def commandFlow(decoded: Either[io.circe.Error, EbMsMessage]): Future[MqttMessage] = {
    Source.single(decoded)
      .via(decodingFlow)
      .via(prepareMessageFlow)
      .via(storeMessageFlow)
      .via(
        ActorFlow.ask(parallelism = 1)(tenantService)((msg: EbMsMessage, replyTo: ActorRef[EdaCommand]) =>
          PassEdaCommand(msg.sender, msg, replyTo, createdAt = System.nanoTime()))(TenantProvider.PassAskTimeout).collect {
          case SendEdaResponse(msg) => msg
          case err: SendResponseError =>
            throw MqttException(MqttMessage(
              edaReqResPath(err.tenant, "error"),
              ByteString(
                DefaultEbMsMessage.Error("0", err.tenant, err.receiver, err.message, Some(err.step)).asJson.toString())), err.message)
        }
      )
      .via(responseFlow)
      .recover {
        case me: MqttException =>
          withRequest(decoded.toOption)(logger.error("Error Stream handling", me))
          me.errorMsg
        case e =>
          withRequest(decoded.toOption)(logger.error("Recover", e))
          MqttMessage("eda/response/error", ByteString(e.getMessage))
      }.runWith(Sink.head[MqttMessage])
  }

  def startCommand(): Future[Done] = runCommand(MqttRequestStream.mqttSource, MqttRequestStream.mqttSink)

  def runCommand(source: Source[MqttMessage, Future[Done]], responseSink: Sink[MqttMessage, _]): Future[Done] = {
    val decider: Supervision.Decider = {
      case e: MqttException => {
        logger.error("Supervision Decider - Resume", e)
        Supervision.Resume
      }
      case _: RuntimeException => Supervision.Resume
      case _ => Supervision.Stop
    }

    logger.info("Start EDA command listener")
    // 261005-ca2: a failed source or response sink (broker unreachable at the first connect, subscribe or
    // publish failure, a lost connection of `requestSource`) is started again with backoff instead of ending the
    // listener. The source tries again after 5 s at the latest: a broker that lost the session drops the requests
    // published before the new subscription (platform#171). The returned Future is the first subscription.
    val restartSettings = RestartSettings(1.second, 30.seconds, 0.2)
    val firstSubscription = Promise[Done]()
    RestartSource.onFailuresWithBackoff(RestartSettings(1.second, 5.seconds, 0.2)) { () =>
      source.mapMaterializedValue { subscribed =>
        firstSubscription.completeWith(subscribed) // same as the deprecated tryCompleteWith: a later restart leaves the first result
        NotUsed
      }
    }.throttle(5, 1.second)
      .map(msg => msg.payload.utf8String)
//      .map(msg => {
//        println(s"MSG: $msg")
//        msg
//      })
      .map(decode[EbMsMessage](_))
      .via(skipRepeated)
      .mapAsync(1)(commandFlow)
      .map(_.withQos(MqttQoS.atLeastOnce))
      .map(msg => {
        logger.debug(s"Answer Message to -> ${msg.topic}")
        msg
      })
      .to(RestartSink.withBackoff(restartSettings)(() => responseSink))
      .withAttributes(ActorAttributes.supervisionStrategy(decider))
      .run()
    firstSubscription.future
  }
}


object MqttRequestStream {
  // more than can be taken up without an acknowledgement: 5 per second for the up to two minutes until a lost link is noticed
  private[energydash] val RememberedRequests = 1000

  def apply(tenantService: ActorRef[EdaCommand],
            messageTransformer: ActorRef[PrepareMessageActor.Command[PrepareMessageActor.PrepareMessageResult]],
            //            messageStore: ActorRef[MessageStorage.Command[MessageStorage.AddMessageResult]],
            conversationEntity: ActorRef[EdaCommand])
           (implicit system: ActorSystem[_]): MqttRequestStream = {
    new MqttRequestStream(tenantService, messageTransformer, conversationEntity)
  }

  // a def: every client gets a persistence of its own, the source is rebuilt after a lost connection
  private def consumerSettings =
    MqttConnectionSettings(
      Config.getMqttConfig.url,
      Config.getMqttConfig.consumerId,
      new MemoryPersistence)
      .withCleanSession(false)

  private def mqttSource: Source[MqttMessage, Future[Done]] = requestSource(consumerSettings, Config.getMqttConfig.subTopic)

  /**
   * The requests on `topic`. A lost connection fails the source, so that `runCommand` starts it again and it
   * subscribes again: the client's automatic reconnect does not, and after a broker restart without the persisted
   * session the listener stayed connected but received nothing (platform#171). A request is acknowledged when it
   * leaves the source; one still waiting inside it when the connection is lost is delivered again by the broker.
   * Buffer of 1: right after a reconnect the client acknowledges on arrival until the connector has switched that off,
   * a full buffer holds the others back. Requests are processed one at a time anyway.
   */
  private[energydash] def requestSource(settings: MqttConnectionSettings, topic: String): Source[MqttMessage, Future[Done]] =
    MqttSource.atLeastOnce(
      settings.withAutomaticReconnect(false),
      MqttSubscriptions(topic, MqttQoS.AtLeastOnce),
      bufferSize = 1
    ).map { m =>
      m.ack() // not awaited: a request acknowledged but held back here would be lost with the connection
      m.message
    }

  private def mqttSink: Sink[MqttMessage, Future[Done]] =
    MqttSink(
      MqttRequestStream.consumerSettings.withAutomaticReconnect(true).withClientId(clientId = s"${Config.getMqttConfig.consumerId}/pong"),
      MqttQoS.atLeastOnce)
}
