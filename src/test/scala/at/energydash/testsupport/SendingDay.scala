package at.energydash.testsupport

import at.energydash.domain.eda.MessageHelper.getNow
import org.scalatest.matchers.{MatchResult, Matcher}

object SendingDay {
  /** The sending day (Vienna) of a document built just before; the day before if the run crossed midnight. */
  val beTheSendingDay: Matcher[String] = Matcher { (date: String) =>
    val days = Seq(getNow(), getNow(Some(-1L))).map(_.toString)
    MatchResult(days.contains(date), s"$date is not the sending day (${days.mkString(" or ")})", s"$date is the sending day")
  }
}
