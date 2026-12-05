package at.energydash.domain.xml

import at.energydash.domain.EbMsMessage
import cmrequest._
import commontypes.v01p20._
import ponton.`package`.{Cmrequestv01p20_SchemaVersionFormat, Commontypesv01p20_DocumentModeFormat, __BooleanXMLFormat}

class CMRequestV0120Document(doc: v01p20.CMRequest) {
  def toDoc: v01p20.CMRequest = doc
}

object CMRequestV0120Document {
  def apply(message: EbMsMessage):CMRequestV0120Document = new CMRequestV0120Document(v01p20.CMRequest(
    MarketParticipantDirectory = v01p20.MarketParticipantDirectory(
      CMRequestFields.routingHeader(message),
      Number01,
      message.messageCode.toString,
      Map(
        ("@DocumentMode", scalaxb.DataRecord[DocumentMode](CMRequestFields.documentMode)),
        ("@Duplicate", scalaxb.DataRecord(false)),
        ("@SchemaVersion", scalaxb.DataRecord[v01p20.SchemaVersion](v01p20.Number01u4620)),
      )
    ),
    ProcessDirectory = v01p20.ProcessDirectory(
      MessageId = message.messageId.get,
      ConversationId = message.conversationId,
      ProcessDate = CMRequestFields.processDate,
      MeteringPoint = message.meter.map(x => x.meteringPoint),
      CMRequestId = message.requestId.get,
      ConsentId = message.meter.flatMap(m=>m.consentId),
      CMRequest = v01p20.ReqType(
        ReqDatType = "EnergyCommunityRegistration",
        DateFrom = CMRequestFields.dateFrom(message),
        DateTo = CMRequestFields.dateTo,
        ECPartFact = CMRequestFields.ecPartFact(message),
        MeteringIntervall = None, //Some(QHValue),
        TransmissionCycle = None, //Some(DValue2),
        ECID = message.ecId,
        ECShare = message.meter.flatMap(_.share),
        EnergyDirection = CMRequestFields.energyDirection(message, v01p20.CONSUMPTION, v01p20.GENERATION)
      )
    )
  ))
}
