package at.energydash.scenario

import at.energydash.testsupport.KnownError.knownError
import at.energydash.testsupport._
import io.circe.parser.parse
import org.apache.pekko.actor.testkit.typed.scaladsl.ScalaTestWithActorTestKit
import org.scalatest.wordspec.AnyWordSpecLike

import java.time.LocalDate

/**
 * S0 — every row of the protocol catalog end to end through the actor graph (protocol-changes.md §5 step 6):
 * outbound rows as `eda/request` to the fake Ponton, inbound rows over HTTP to MQTT. No scenario is written per
 * protocol version — a new catalog row is tested here too.
 */
class CatalogScenarioSpec extends ScalaTestWithActorTestKit with AnyWordSpecLike with ScenarioSupport {
  import at.energydash.domain.JsonImplicit._
  import io.circe.generic.auto._
  import io.circe.syntax._

  private lazy val g = graph("catalog")
  override def afterAll(): Unit = { g.stop(); super.afterAll() }

  private val process = ProtocolCatalog.codes.map(c => c.code -> c.process).toMap
  private val IdFormat = """RC100401\d{8}\d+\d{10}"""

  /**
   * Nothing of the refused request reached the fake Ponton. eda/request is handled one request after the other
   * (MqttRequestStream, mapAsync(1)): a request of another type sent next is the first one there.
   */
  private def nothingSent(refusedCode: String): Unit = {
    val next = if (refusedCode == "ANFORDERUNG_ECON") ProtocolCatalog.row("ANFORDERUNG_ECOF", "02.30")
      else ProtocolCatalog.row("ANFORDERUNG_ECON", "02.40")
    request(next.message.asJson)
    awaitPonton(1).map(r => SoapEnvelope.header(r.envelope)("MessageType")) shouldBe List(next.code)
    await(s"eda/response/rc100401/protocol/${process(next.code).toLowerCase}") // its echo, not left for the next test
  }

  "S0: outbound" should {
    ProtocolCatalog.outbound.foreach { row =>
      s"S0: ${row.name}" in {
        g
        def run(): Unit = {
          val before = Normalise.dateTokens(LocalDate.now(Normalise.Vienna))
          request(row.message.asJson)
          val sent = awaitPonton(1)
          val after = Normalise.dateTokens(LocalDate.now(Normalise.Vienna))
          assert(sent.size == 1, "one SOAP request at the fake Ponton")
          val env = sent.head.envelope
          val header = SoapEnvelope.header(env)
          header("MessageId") should fullyMatch regex """MSG\d{10}@RC100401"""
          val echo = await(s"eda/response/rc100401/protocol/${process(row.code).toLowerCase}")
          echo.hcursor.downField("messageId").as[String].toOption.get should fullyMatch regex IdFormat
          if (row.knownError.isEmpty) {
            Golden.check(row.goldenBase + ".header", Seq(Normalise.header(header)))
            Golden.check(row.goldenBase + ".xml", Seq(before, after).distinct.map(d => Normalise.document(SoapEnvelope.document(env), d)))
          } else {
            row.headerVersion.foreach(v => header("MessageVersion") shouldBe v)
            row.xsd.foreach(x => Xsd.validate(SoapEnvelope.document(env), x))
          }
        }
        def notSent(): Unit = {
          request(row.message.asJson)
          val error = await("eda/response/rc100401/protocol/error")
          error.hcursor.downField("errorMessage").as[String].toOption.get should include (row.code)
          nothingSent(row.code)
        }
        val outcome = () => if (row.sends) run() else notSent()
        row.knownError match {
          case None => outcome()
          case Some(id) => knownError(id)(outcome())
        }
      }
    }
  }

  "S0: unknown ecType" should {
    // platform#229, E2: not sent as RC_L; the decoder refuses the request (error topic), nothing reaches Ponton
    "S0: ANFORDERUNG_CPF 01.10 with an ecType eda-xp does not know" in {
      g
      val cpf = ProtocolCatalog.row("ANFORDERUNG_CPF", "01.10")
      request(cpf.message.asJson.deepMerge(io.circe.Json.obj("ecType" -> io.circe.Json.fromString("PC"))))
      val error = await("eda/response/error")
      error.hcursor.downField("errorMessage").as[String].toOption.get shouldBe "Parse Payload"
      nothingSent(cpf.code)
    }
  }

  "S0: inbound" should {
    ProtocolCatalog.inbound.filter(r => r.via == "ponton" || r.via == "upload").foreach { row =>
      s"S0: ${row.name}" in {
        g
        val doc = Fixtures.ebUtilitiesDocument(Fixtures.xml(row.fixture)).get
        val (sender, receiver) = Fixtures.routing(doc)
        val status = row.via match {
          case "ponton" => postMessage(g, Fixtures.inboundEnvelope(doc, sender, receiver, row.code))
          case _ => upload(g, s"${process(row.code)}_01.00", doc.toString)
        }
        status.isSuccess shouldBe true
        val published = await(s"eda/response/${receiver.toLowerCase}/protocol/${process(row.code).toLowerCase}")
        published shouldBe parse(Fixtures.text(s"protocol/golden/${row.golden}")).toOption.get
      }
    }
  }
}
