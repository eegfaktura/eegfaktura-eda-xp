package at.energydash

import org.apache.pekko.actor.testkit.typed.scaladsl.ScalaTestWithActorTestKit
import org.apache.pekko.actor.typed.ActorSystem
import org.apache.pekko.stream.Materializer
import org.apache.pekko.stream.connectors.mqtt.MqttConnectionSettings
import org.apache.pekko.util.ByteString
import at.energydash.mqtt.MqttSourceSettings
import at.energydash.testsupport.TestBroker
import io.moquette.broker.Server
import io.netty.buffer.Unpooled
import io.netty.handler.codec.mqtt.{MqttMessageBuilders, MqttQoS}
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence

trait MqttBaseSpec extends ScalaTestWithActorTestKit {
  import MqttSourceSpec._

  /** A def: the broker's port is claimed per use of `TestBroker`, not once per spec instance. */
  def connectionSettings = MqttConnectionSettings(
    TestBroker.Url,
    "test-client",
    new MemoryPersistence
  )

  def publish(topic: String, payload: String)(implicit server: Server) = {
    val msg =
      MqttMessageBuilders.publish.topicName(topic)
        .retained(false)
        .qos(MqttQoS.AT_MOST_ONCE)
        .payload(Unpooled.copiedBuffer(ByteString(payload).toByteBuffer)).build
    server.internalPublish(msg, "INTRLPUB")
  }

  def withBroker(subscriptions: Map[String, Int], serverAuth: Option[(String, String)] = None)(test: FixtureParam => Any) = {
    val mat: Materializer = Materializer(system)

    TestBroker.withBroker { mqttServer =>
      val settings = MqttSourceSettings(
        connectionSettings,
        subscriptions
      )
      test(FixtureParam(settings, mqttServer, system, mat))
    }
  }


}

object MqttSourceSpec {

  def fixture(p: FixtureParam) = new {
    implicit val mqttServer = p.mqttServer
    implicit val system = p.sys
    implicit val materializer = p.mat
  }

  case class FixtureParam(settings: MqttSourceSettings, mqttServer: Server, sys: ActorSystem[_], mat: Materializer)

}