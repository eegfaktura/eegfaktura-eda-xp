package at.energydash.domain.eda

import at.energydash.domain.{EbMsMessage, Meter, Timeline}
import at.energydash.domain.enums.{EbMsMessageType, MeterDirectionType}
import at.energydash.testsupport.Xsd
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

import java.time.{LocalDateTime, OffsetDateTime, ZoneId}
import java.util.Date
import scala.xml.Node

/** DateTimeFrom/To of ANFORDERUNG_PT and ANFORDERUNG_ECP: Vienna wall time with the real offset (261205-mm2 #4). */
class CPRequestTimeWindowSpec extends AnyWordSpec with Matchers {
  private def at(s: String): Date = Date.from(LocalDateTime.parse(s).atZone(ZoneId.of("Europe/Vienna")).toInstant)

  private def window(code: EbMsMessageType.Value, version: String, from: Date, to: Date): Node = {
    val message = EbMsMessage(conversationId = "RC100401209901010000000000000002", requestId = Some("TESTREQ1"),
      messageId = Some("RC100401209901010000000000000001"), sender = "RC100401", receiver = "AT003000",
      messageCode = code, messageCodeVersion = Some(version), meter = Some(Meter("AT0030000000000000000000000401001", Some(MeterDirectionType.CONSUMPTION))),
      ecId = Some("AT00300000000RC100401000000000001"),
      timeline = Some(Timeline(from, to)))
    MessageHelper.getEdaMessageByTypeTry(message).get.toXML
  }

  private val builders = Seq(
    ("ANFORDERUNG_PT 03.00", EbMsMessageType.ENERGY_SYNC_REQ, "03.00"),
    ("ANFORDERUNG_ECP 02.00", EbMsMessageType.ZP_LIST, "02.00"),
    ("ANFORDERUNG_ECP 02.10", EbMsMessageType.ZP_LIST, "02.10"))

  for ((name, code, version) <- builders) {
    s"$name" should {
      def stamps(from: String, to: String): (String, String) = stampsOf(at(from), at(to))
      def stampsOf(from: Date, to: Date): (String, String) = {
        val node = window(code, version, from, to)
        Xsd.validate(node, "CPRequest_01p12.xsd")
        val ext = node \ "ProcessDirectory" \ "Extension"
        ((ext \ "DateTimeFrom").text, (ext \ "DateTimeTo").text)
      }
      "carry +02:00 in summer, +01:00 in winter" in {
        stamps("2026-07-01T00:00:00", "2026-07-31T23:45:00") shouldBe ("2026-07-01T00:00:00+02:00", "2026-07-31T23:45:00+02:00")
        stamps("2026-01-01T00:00:00", "2026-01-31T23:45:00") shouldBe ("2026-01-01T00:00:00+01:00", "2026-01-31T23:45:00+01:00")
      }
      "switch the offset on the daylight saving change days" in {
        stamps("2026-03-29T23:45:00", "2026-10-25T00:00:00") shouldBe ("2026-03-29T23:45:00+02:00", "2026-10-25T00:00:00+02:00")
        stamps("2026-10-25T23:45:00", "2026-10-25T23:45:00")._1 shouldBe "2026-10-25T23:45:00+01:00"
      }
      "use the new offset in the switch hours" in {
        stamps("2026-03-29T00:00:00", "2026-03-29T00:00:00")._1 shouldBe "2026-03-29T00:00:00+01:00"
        def utc(s: String) = Date.from(OffsetDateTime.parse(s).toInstant)
        // spring forward: 01:00Z is 03:00 Vienna (02:xx does not exist)
        stampsOf(utc("2026-03-29T01:00:00Z"), utc("2026-03-29T01:00:00Z"))._1 shouldBe "2026-03-29T03:00:00+02:00"
        // the repeated hour of 25.10.: 00:45Z and 01:00Z are both 02:xx Vienna, with different offsets
        stampsOf(utc("2026-10-25T00:45:00Z"), utc("2026-10-25T01:00:00Z")) shouldBe ("2026-10-25T02:45:00+02:00", "2026-10-25T02:00:00+01:00")
      }
    }
  }
}
