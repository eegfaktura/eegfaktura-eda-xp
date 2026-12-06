package at.energydash.domain.eda

import at.energydash.domain.EbMsMessage
import at.energydash.domain.xml.CPRequestV0112Document
import ponton.`package`.Cprequestv01p12_CPRequestFormat
import scalaxb.CanWriteXML

import scala.util.Try
import scala.xml.{NamespaceBinding, Node}

case class CPRequestMeteringValue(message: EbMsMessage) extends EdaMessage {
  override def getVersion(version: Option[String] = None): Try[EdaXMLMessage[_]] = message.messageCodeVersion match {
    case Some("03.00") => Try(CPRequestMeteringValueXMLMessage(message))
    case _ => fallbackVersion()
  }
}

case class CPRequestMeteringValueXMLMessage(message: EbMsMessage) extends EdaXMLMessage[cprequest.v01p12.CPRequest] {
  override implicit val edaTypeCanWrite: CanWriteXML[cprequest.v01p12.CPRequest] = Cprequestv01p12_CPRequestFormat
  override def rootNodeLabel: Some[String] = Some("CPRequest")

  override def schemaLocation: Option[String] = Some("http://www.ebutilities.at/schemata/customerprocesses/cprequest/01p12 " +
    "http://www.ebutilities.at/schemata/customerprocesses/CR_REQ_PT/03.00/ANFORDERUNG_PT")

  def toDoc:cprequest.v01p12.CPRequest = CPRequestV0112Document(message)
    .withExtension(message.timeline.map(t => {
      cprequest.v01p12.Extension(
        DateTimeFrom = Some(MessageHelper.viennaMinute(t.from)),
        DateTimeTo = Some(MessageHelper.viennaMinute(t.to)),
        AssumptionOfCosts = false)
    })).toDoc

  override def toScope: NamespaceBinding = scalaxb.toScope(
    None -> "http://www.ebutilities.at/schemata/customerprocesses/cprequest/01p12",
    Some("ct") -> "http://www.ebutilities.at/schemata/customerprocesses/common/types/01p20",
    Some("xsi") -> "http://www.w3.org/2001/XMLSchema-instance",
  )

  def toXML: Node = {
    scalaxb.toXML[cprequest.v01p12.CPRequest](toDoc, schemaLocation, rootNodeLabel,
      toScope,
      true).head
  }
}
