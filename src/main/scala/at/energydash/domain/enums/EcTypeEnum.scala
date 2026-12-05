package at.energydash.domain.enums

import io.circe.{Decoder, Encoder}

object EcTypeEnum extends Enumeration {
  type EcTypeEnum = Value

  implicit val decoder: Decoder[Value] = Decoder.decodeEnumeration(this)
  implicit val encoder: Encoder[Value] = Encoder.encodeEnumeration(this)

  val BEG: EcTypeEnum.Value = Value("BEG")
  val LOCAL: EcTypeEnum.Value = Value("LOCAL")
  val REGIONAL: EcTypeEnum.Value = Value("REGIONAL")
  val GEA: EcTypeEnum.Value = Value("GEA")
  // Peer-to-Peer and Eigenversorgung (ElWG, platform#229): ECType PP / SC, only in ECMPList 01p20
  val P2P: EcTypeEnum.Value = Value("P2P")
  val EVA: EcTypeEnum.Value = Value("EVA")

  /** The ECType code in the EDA schemas (ECMPList); PP and SC exist only from ECMPList 01p20 on. */
  def edaCode(t: Value): String = t match {
    case BEG => "CC"
    case LOCAL => "RC_L"
    case REGIONAL => "RC_R"
    case GEA => "GC"
    case P2P => "PP"
    case EVA => "SC"
    case other => throw new IllegalArgumentException(s"$other without a known ecType")
  }
}

object EcDisModelEnum extends Enumeration {
  type EcDisModelEnum = Value

  implicit val decoder: Decoder[Value] = Decoder.decodeEnumeration(this)
  implicit val encoder: Encoder[Value] = Encoder.encodeEnumeration(this)

  val STATIC: EcDisModelEnum.Value = Value("STATIC")
  val DYNAMIC: EcDisModelEnum.Value = Value("DYNAMIC")
}