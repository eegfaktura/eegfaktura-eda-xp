package at.energydash.testsupport

import java.net.{InetAddress, ServerSocket}

/** Free loopback ports for the stand-ins a test starts itself, so a second run or a left-over server cannot collide. */
object TestPorts {
  def free(): Int = {
    val s = new ServerSocket(0, 1, InetAddress.getLoopbackAddress)
    try s.getLocalPort finally s.close()
  }
}
