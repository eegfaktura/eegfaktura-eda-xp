package at.energydash.actors

import org.apache.pekko.actor.typed.Behavior
import org.apache.pekko.actor.typed.scaladsl.{AbstractBehavior, ActorContext, Behaviors}
import at.energydash.actors.http.PekkoHttpHandler
import at.energydash.actors.soap.PontonRequest
import at.energydash.domain.eda.MessageHelper

import scala.util.{Failure, Success}


class PontonService(context: ActorContext[EdaCommand]) extends AbstractBehavior[EdaCommand](context) {

  import context._
  private val service = (new PontonRequest(context.system) with PekkoHttpHandler).service

  override def onMessage(msg: EdaCommand): Behavior[EdaCommand] = {
    msg match {
      case SendEdaCommand(ebmsMessage, replyTo) =>
        service.sendRequest(ebmsMessage)(context.executionContext) onComplete {
          case Success(_) => replyTo ! SendEdaResponse(ebmsMessage)
          case Failure(exception) => replyTo ! SendResponseError(ebmsMessage.sender, ebmsMessage.receiver, exception.getMessage, "Send KEP")
        }
        Behaviors.same
    }
  }
}

object PontonService {
  def buildMessageId(sender: String, seqId: Long) = s"MSG${MessageHelper.formatSeqNumber(seqId)}@${sender}"
  def apply(): Behavior[EdaCommand] = Behaviors.setup(context => new PontonService(context))
}
