package at.energydash.domain.xml

import at.energydash.domain.EbMsMessage
import cmrequest.v01p30
import commontypes.v01p20._
import ponton.`package`.{Cmrequestv01p30_SchemaVersionFormat, Commontypesv01p20_DocumentModeFormat, __BooleanXMLFormat}

class CMRequestV0130Document(doc: v01p30.CMRequest) {
  def toDoc: v01p30.CMRequest = doc
}

object CMRequestV0130Document {
  def apply(message: EbMsMessage):CMRequestV0130Document = new CMRequestV0130Document(v01p30.CMRequest(
    MarketParticipantDirectory = v01p30.MarketParticipantDirectory(
      CMRequestFields.routingHeader(message),
      Number01,
      message.messageCode.toString,
      Map(
        ("@DocumentMode", scalaxb.DataRecord[DocumentMode](CMRequestFields.documentMode)),
        ("@Duplicate", scalaxb.DataRecord(false)),
        ("@SchemaVersion", scalaxb.DataRecord[v01p30.SchemaVersion](v01p30.Number01u4630)),
      )
    ),
    ProcessDirectory = v01p30.ProcessDirectory(
      MessageId = message.messageId.get,
      ConversationId = message.conversationId,
      ProcessDate = CMRequestFields.processDate,
      MeteringPoint = message.meter.map(x => x.meteringPoint),
      CMRequestId = message.requestId.get,
      ConsentId = message.meter.flatMap(m=>m.consentId),
      CMRequest = Some(v01p30.ReqType(
        ReqDatType = "EnergyCommunityRegistration",
        DateFrom = CMRequestFields.dateFrom(message),
        DateTo = CMRequestFields.dateTo,
        ECPartFact = CMRequestFields.ecPartFact(message),
        MeteringIntervall = Some(v01p30.QH),
        TransmissionCycle = None, //Some(v01p30.D),
        ECID = message.ecId,
        ECShare = message.meter.flatMap(_.share),
        EnergyDirection = CMRequestFields.energyDirection(message, v01p30.CONSUMPTION, v01p30.GENERATION)
      ))
    )
  ))
}
