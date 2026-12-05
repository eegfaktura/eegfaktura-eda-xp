package at.energydash.mailer

import at.energydash.domain.dao.TenantConfig
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

import javax.mail.{Flags, Folder, Message, Store}

/** CQ 261205-mm1-2: Fetcher.fetch closes store and inbox with Using.resource; the Releasables close only what is open. */
class FetcherSpec extends AnyWordSpec with Matchers {
  private val tenantConfig = TenantConfig("myeeg", "KEP", Some("email.com"), Some("email.com"), Some(0), Some("smtp.mail.com"),
    Some(0), Some("sepp"), Some("password"), Some(""), Some(""), true)
  private def store(): Store = ConfiguredMailer.createSession(tenantConfig).getStore()

  /** The folder of the mock mailbox reports itself open always: this one knows its state and counts its closes. */
  private class CountingFolder(s: Store, var open: Boolean) extends Folder(s) {
    var closes = 0
    override def isOpen: Boolean = open
    override def close(expunge: Boolean): Unit = { closes += 1; open = false }
    private def unused = throw new UnsupportedOperationException
    override def getName: String = unused
    override def getFullName: String = unused
    override def getParent: Folder = unused
    override def exists(): Boolean = unused
    override def list(pattern: String): Array[Folder] = unused
    override def getSeparator: Char = unused
    override def getType: Int = unused
    override def create(`type`: Int): Boolean = unused
    override def hasNewMessages: Boolean = unused
    override def getFolder(name: String): Folder = unused
    override def delete(recurse: Boolean): Boolean = unused
    override def renameTo(f: Folder): Boolean = unused
    override def open(mode: Int): Unit = unused
    override def getPermanentFlags: Flags = unused
    override def getMessageCount: Int = unused
    override def getMessage(msgnum: Int): Message = unused
    override def appendMessages(msgs: Array[Message]): Unit = unused
    override def expunge(): Array[Message] = unused
  }

  "The close of the inbox" should {
    "leave an inbox that is not open alone and close an open one" in {
      val closed = new CountingFolder(store(), open = false)
      Fetcher.folderReleasable.release(closed)
      closed.closes shouldBe 0
      val open = new CountingFolder(store(), open = true)
      Fetcher.folderReleasable.release(open)
      open.closes shouldBe 1
    }
  }

  "The close of the store" should {
    "leave a store that is not connected alone and close a connected one" in {
      val notConnected = store()
      noException should be thrownBy Fetcher.storeReleasable.release(notConnected)
      notConnected.isConnected shouldBe false
      val connected = store()
      connected.connect()
      Fetcher.storeReleasable.release(connected)
      connected.isConnected shouldBe false
    }
  }
}
