package at.energydash.domain.xml

import at.energydash.config.Config
import at.energydash.domain.EbMsMessage
import at.energydash.domain.eda.MessageHelper.{buildCalendarDate, getNow, xmlDateTime}
import at.energydash.domain.enums.MeterDirectionType
import commontypes.v01p20._
import ponton.`package`.Commontypesv01p20_AddressTypeFormat
import scalaxb.Helper

import java.util.Date
import javax.xml.datatype.XMLGregorianCalendar

/**
 * Field values shared by the CMRequest builders V01.20, V01.21 and V01.30; the routing header and the document
 * mode are shared by every outbound builder, so an EDA rule is changed in one place.
 */
private[xml] object CMRequestFields {
  def routingHeader(message: EbMsMessage): RoutingHeader = RoutingHeader(
    RoutingAddress(message.sender, Map(("@AddressType", scalaxb.DataRecord[AddressType](ECNumber)))),
    RoutingAddress(message.receiver, Map(("@AddressType", scalaxb.DataRecord[AddressType](ECNumber)))),
    xmlDateTime(new Date)
  )

  def documentMode: DocumentMode = Config.interfaceMode match {
    case "SIMU" => SIMU
    case _ => PROD
  }

  // sending day (Vienna), EC_REQ_ONL/EC_REQ_OFF: "immer mit dem Anfragedatum"
  def processDate: XMLGregorianCalendar = Helper.toCalendar(getNow().toString)

  def dateFrom(message: EbMsMessage): XMLGregorianCalendar = Helper.toCalendar(
    message.meter.flatMap(m => m.from.map(f => buildCalendarDate(f)))
      .getOrElse(getNow(Some(1)).toString))

  // EC_REQ_ONL/EC_REQ_OFF 3: "Bis-Datum darf … nicht befüllt werden" (platform#275)
  val dateTo: Option[XMLGregorianCalendar] = None

  def ecPartFact(message: EbMsMessage): Option[BigDecimal] = message.meter.map(m => m.partFact.getOrElse(100))

  /** The version's CONSUMPTION or GENERATION value; CONSUMPTION when the direction is unknown. */
  def energyDirection[A](message: EbMsMessage, consumption: A, generation: A): Option[A] = message.meter.map { m =>
    m.direction match {
      case Some(MeterDirectionType.GENERATION) => generation
      case _ => consumption
    }
  }
}
