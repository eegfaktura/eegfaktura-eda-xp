package at.energydash.mqtt

import at.energydash.mqtt.MqttProtocol._
import at.energydash.testsupport.TestBroker
import org.apache.pekko.actor.testkit.typed.scaladsl.ScalaTestWithActorTestKit
import org.scalatest.concurrent.Eventually
import org.scalatest.wordspec.AnyWordSpecLike

import scala.concurrent.duration._
import scala.jdk.CollectionConverters._

/**
 * The MQTT stream ends with its actor (platform#298): a stopped `MqttSystem` leaves no MQTT client that
 * reconnects later under its id, and a restarted one does not run next to its successor. With the production
 * client id such leftovers knocked the live client off the broker and broke whatever test ran then.
 */
class MqttSystemLifecycleSpec extends ScalaTestWithActorTestKit with AnyWordSpecLike with Eventually {
  private val ShortBackoff = 200.millis
  /** Longer than the client's reconnect delay (1 s at first), so a leftover would have connected by then. */
  private val Quiet = 4.seconds

  /** Paho names its threads "MQTT Con: <client id>", "MQTT Reconnect: <client id>", ... */
  private def clientThreads(clientId: String): Seq[String] =
    Thread.getAllStackTraces.keySet.asScala.toSeq.filter(t => t.isAlive && t.getName.startsWith("MQTT ") && t.getName.endsWith(s": $clientId")).map(_.getName).sorted

  private def noClientLeft(clientId: String): Unit =
    eventually(timeout(5.seconds), interval(100.millis))(clientThreads(clientId) shouldBe empty)

  "a stopped MqttSystem" should {
    "leave no client behind that connects again (was connected)" in TestBroker.withBroker { server =>
      val cfg = TestBroker.mqttConfig
      val ref = spawn(MqttSystem(cfg, ShortBackoff, ShortBackoff * 5))
      eventually(timeout(10.seconds), interval(100.millis))(TestBroker.isConnected(server, cfg.clientId) shouldBe true)
      testKit.stop(ref)
      eventually(timeout(5.seconds), interval(50.millis))(TestBroker.isConnected(server, cfg.clientId) shouldBe false)
      val connects = TestBroker.connectCount(server, cfg.clientId)
      Thread.sleep(Quiet.toMillis) // nothing to wait for: the check is that nothing happens
      TestBroker.connectCount(server, cfg.clientId) shouldBe connects
      noClientLeft(cfg.clientId)
    }

    "leave no client behind that connects again (still connecting: no broker yet)" in {
      val cfg = TestBroker.mqttConfig
      val ref = spawn(MqttSystem(cfg, ShortBackoff, ShortBackoff * 5))
      Thread.sleep(500) // let the client try and fail at least once
      testKit.stop(ref)
      TestBroker.withBroker { server =>
        Thread.sleep(Quiet.toMillis)
        TestBroker.connectCount(server, cfg.clientId) shouldBe 0
        noClientLeft(cfg.clientId)
      }
    }
  }

  "a restarted MqttSystem" should {
    "replace its client instead of running a second one" in TestBroker.withBroker { server =>
      val cfg = TestBroker.mqttConfig
      val ref = spawn(MqttSystem(cfg, ShortBackoff, ShortBackoff * 5))
      eventually(timeout(10.seconds), interval(100.millis))(TestBroker.isConnected(server, cfg.clientId) shouldBe true)
      ref ! TerminatedWithError(new RuntimeException("test: stream failed"))
      eventually(timeout(10.seconds), interval(100.millis)) {
        TestBroker.connectCount(server, cfg.clientId) shouldBe 2
        TestBroker.isConnected(server, cfg.clientId) shouldBe true
      }
      Thread.sleep(Quiet.toMillis)
      TestBroker.connectCount(server, cfg.clientId) shouldBe 2 // a leftover first client would have knocked the second off
      clientThreads(cfg.clientId).count(_.startsWith("MQTT Rec: ")) shouldBe 1
      testKit.stop(ref)
      noClientLeft(cfg.clientId)
    }
  }
}
