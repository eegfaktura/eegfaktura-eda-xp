package at.energydash.config

import com.typesafe.config.{ConfigFactory, Config => TypesafeConfig}

import java.time.Duration

object Config {
  import scala.jdk.CollectionConverters._

  /** The one MQTT broker: the publishing system (`baseName`) and the request stream (`subTopic`, `consumerId`). */
  case class MqttConfig(host: String, port: Int, baseName: String, subTopic: String, consumerId: String,
                        clientId: String = DefaultClientId) {
    def url: String = s"tcp://$host:$port"
  }

  /** MQTT client id of the publishing system. Production keeps this one; tests give each instance its own, since the broker drops a client when a second one connects with the same id. */
  val DefaultClientId = "eda2mqtt-client-messages"

  case class ServerConfig(host: String, port: Int)

  lazy val config = ConfigFactory.load()
  config.checkValid(ConfigFactory.defaultReference)

  lazy val emailPersistInbox = config.getString("epmsmail.mail.inbox")
  lazy val adminSrvConfig: TypesafeConfig = config.getConfig("epmsmail.admin")
  lazy val adminMailFrom: String = config.getString("epmsmail.admin.from")
  lazy val grpcSrvConfig: TypesafeConfig = config.getConfig("app.grpc")
  lazy val testReceiver: String = config.getString("epmsmail.mail.test.receiver")
  lazy val testEnabled: Boolean = config.getBoolean("epmsmail.mail.test.enable")
  lazy val interval: String => Duration = (domain: String) => config.getDuration(s"epmsmail.mail.${domain}.interval")

  lazy val getMqttConfig: MqttConfig = MqttConfig(
    config.getString("epmsmail.mqtt.host"), config.getInt("epmsmail.mqtt.port"), "eda/response",
    config.getString("epmsmail.mqtt.sub-topic"), config.getString("epmsmail.mqtt.consumer-id"))

  lazy val errorTopic = config.getString("epmsmail.mqtt.topics.errorTopic")

  def getDomain(domain: String):Map[String, Object] = config.getConfig(s"epmsmail.mail.${domain}.javaxmail").entrySet().asScala.map(e => e.getKey -> e.getValue.unwrapped()).toMap

  /**
   * Document mode of outbound EDA documents: only PROD or SIMU (any case). Anything else is an
   * error; it used to fall through to PROD (legally binding) in every builder.
   */
  def interfaceMode: String = config.getString("app.interface.mode").trim.toUpperCase match {
    case m @ ("PROD" | "SIMU") => m
    case other => throw new IllegalStateException(s"app.interface.mode must be PROD or SIMU, got '$other'")
  }

  def edaKepServer: TypesafeConfig = config.getConfig("app.kepserver")

  def superviseType: Option[String] = config.optionalString("app.supervise-type")

  def serverConfig: ServerConfig = ServerConfig(
    config.getString("app.server.host"),
    config.getInt("app.server.port")
  )
}