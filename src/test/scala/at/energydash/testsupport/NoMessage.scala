package at.energydash.testsupport

import at.energydash.actors.MqttPublisher.{MqttCommand, MqttPublishError}
import org.apache.pekko.actor.testkit.typed.scaladsl.TestProbe

/**
 * "Nothing was published": instead of waiting a fixed time for a message that must not come, sends the probe a
 * marker and expects it next. A message the code under test sent before its answer left is in the probe's mailbox
 * before the marker (the test sends it after the answer), so one that was sent shows up as the unexpected
 * message; no wall-clock window.
 */
object NoMessage {
  def expect(probe: TestProbe[MqttCommand]): Unit = {
    val marker = MqttPublishError("no-message-marker", "nothing was published before this")
    probe.ref ! marker
    probe.expectMessage(marker)
  }
}
