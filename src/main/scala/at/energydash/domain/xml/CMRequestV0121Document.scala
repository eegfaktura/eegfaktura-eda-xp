package at.energydash.domain.xml

import at.energydash.domain.EbMsMessage
import cmrequest._
import commontypes.v01p20._
import ponton.`package`.{Cmrequestv01p21_SchemaVersionFormat, Commontypesv01p20_DocumentModeFormat, __BooleanXMLFormat}

class CMRequestV0121Document(doc: v01p21.CMRequest) {
  def toDoc: v01p21.CMRequest = doc
}

object CMRequestV0121Document {
  def apply(message: EbMsMessage):CMRequestV0121Document = new CMRequestV0121Document(v01p21.CMRequest(
    MarketParticipantDirectory = v01p21.MarketParticipantDirectory(
      OutboundFields.routingHeader(message),
      Number01,
      message.messageCode.toString,
      Map(
        ("@DocumentMode", scalaxb.DataRecord[DocumentMode](OutboundFields.documentMode)),
        ("@Duplicate", scalaxb.DataRecord(false)),
        ("@SchemaVersion", scalaxb.DataRecord[v01p21.SchemaVersion](v01p21.Number01u4621)),
      )
    ),
    ProcessDirectory = v01p21.ProcessDirectory(
      MessageId = message.messageId.get,
      ConversationId = message.conversationId,
      ProcessDate = OutboundFields.processDate,
      MeteringPoint = message.meter.map(x => x.meteringPoint),
      CMRequestId = message.requestId.get,
      ConsentId = message.meter.flatMap(m=>m.consentId),
      CMRequest = Some(v01p21.ReqType(
        ReqDatType = "EnergyCommunityRegistration",
        DateFrom = OutboundFields.dateFrom(message),
        DateTo = OutboundFields.dateTo,
        ECPartFact = OutboundFields.ecPartFact(message),
        MeteringIntervall = None, //Some(QHValue),
        TransmissionCycle = None, //Some(DValue2),
        ECID = message.ecId,
        ECShare = message.meter.flatMap(_.share),
        EnergyDirection = OutboundFields.energyDirection(message, v01p21.CONSUMPTION, v01p21.GENERATION)
      ))
    )
  ))
}
