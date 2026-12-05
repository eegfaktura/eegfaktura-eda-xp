package at.energydash.domain.xml

import at.energydash.domain.EbMsMessage
import at.energydash.domain.eda.MessageHelper
import cprequest.v01p12.{CPRequest, Extension}
import ponton.`package`.{Commontypesv01p20_DocumentModeFormat, Cprequestv01p12_SchemaVersionFormat, __BooleanXMLFormat}
import scalaxb.Helper


case class CPRequestV0112Document(doc: CPRequest, message: EbMsMessage) {

  def withExtension(extension: Option[Extension]): CPRequestV0112Document =
    copy(doc =
      doc.copy(ProcessDirectory =
        doc.ProcessDirectory.copy(Extension = extension)))

  def toDoc: CPRequest = doc
}

object CPRequestV0112Document {

  def apply(message: EbMsMessage): CPRequestV0112Document = new CPRequestV0112Document(
    doc = CPRequest(
      cprequest.v01p12.MarketParticipantDirectory(
        CMRequestFields.routingHeader(message),
        commontypes.v01p20.Number01,
        message.messageCode.toString,
        Map(
          ("@DocumentMode", scalaxb.DataRecord[commontypes.v01p20.DocumentMode](CMRequestFields.documentMode)),
          ("@Duplicate", scalaxb.DataRecord(false)),
          ("@SchemaVersion", scalaxb.DataRecord[cprequest.v01p12.SchemaVersion](cprequest.v01p12.Number01u4612)),
        )
      ),
      cprequest.v01p12.ProcessDirectory(
        MessageId = message.messageId.get,
        ConversationId = message.conversationId,
        ProcessDate = Helper.toCalendar(MessageHelper.getProcessDate),
        MeteringPoint = message.meter.map(x=>x.meteringPoint).getOrElse(""),
      )
    ),
    message
  )
}
