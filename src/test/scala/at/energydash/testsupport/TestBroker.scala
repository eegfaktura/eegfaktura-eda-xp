package at.energydash.testsupport

import at.energydash.config.Config
import at.energydash.config.Config.MqttConfig
import io.moquette.broker.Server
import io.moquette.broker.config.MemoryConfig
import io.moquette.interception.AbstractInterceptHandler
import io.moquette.interception.messages.{InterceptConnectMessage, InterceptConnectionLostMessage, InterceptDisconnectMessage}

import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import scala.jdk.CollectionConverters._

/**
 * Embedded MQTT broker (moquette) on a free loopback port, no persistence; never writes `data/`.
 *
 * The port is claimed on first use (`Port`, `Url`, `mqttConfig`, `start`) and kept until `stop`, so a client
 * can be configured before the broker is up and a restart (`restart`) comes back on the same port. The next
 * use after `stop` claims a new port: a client a test leaves behind then reconnects to a closed port, not to
 * the broker of the next spec.
 *
 * Takeover guard: the broker drops a client when a second one connects with its id (platform#298). `stop`
 * fails with the ids that did so, instead of the clients knocking each other off in the background.
 */
object TestBroker {
  private val lock = new Object
  private var claimed = 0
  private val connected = new ConcurrentHashMap[Server, java.util.Set[String]]()
  private val connects = new ConcurrentHashMap[Server, ConcurrentHashMap[String, AtomicInteger]]()
  private val takeovers = new ConcurrentHashMap[Server, java.util.List[String]]()

  def Port: Int = lock.synchronized { if (claimed == 0) claimed = TestPorts.free(); claimed }
  def Url: String = s"tcp://127.0.0.1:$Port"

  /** The service's MQTT settings against this broker, with a client id of its own (the production one is fixed). */
  def mqttConfig: MqttConfig =
    Config.getMqttConfig.copy(host = "127.0.0.1", port = Port, clientId = s"test-mqtt-${System.nanoTime()}")

  /** For a service that reads its broker address from `Config` (the real `SupervisorActor`): the broker on that port. */
  def startOn(fixedPort: Int): Server = { lock.synchronized { claimed = fixedPort }; start() }

  def start(): Server = {
    val props = new Properties()
    props.setProperty("port", Port.toString)
    props.setProperty("host", "127.0.0.1")
    props.setProperty("allow_anonymous", "true")
    props.setProperty("persistence_enabled", "false")
    val server = new Server()
    val ids = java.util.concurrent.ConcurrentHashMap.newKeySet[String]()
    val hits = java.util.Collections.synchronizedList(new java.util.ArrayList[String]())
    val counts = new ConcurrentHashMap[String, AtomicInteger]()
    connected.put(server, ids); takeovers.put(server, hits); connects.put(server, counts)
    // the interceptor calls arrive in order on one thread
    server.startServer(new MemoryConfig(props), java.util.List.of(new AbstractInterceptHandler {
      override def getID: String = "takeover-guard"
      override def onConnect(m: InterceptConnectMessage): Unit = {
        counts.computeIfAbsent(m.getClientID, _ => new AtomicInteger()).incrementAndGet()
        if (!ids.add(m.getClientID)) hits.add(m.getClientID)
      }
      override def onDisconnect(m: InterceptDisconnectMessage): Unit = ids.remove(m.getClientID)
      override def onConnectionLost(m: InterceptConnectionLostMessage): Unit = ids.remove(m.getClientID)
      override def onSessionLoopError(error: Throwable): Unit = ()
    }))
    server
  }

  /** Whether a session of `clientId` is open on this broker right now (the guard sees it from the CONNECT and DISCONNECT events). */
  def isConnected(server: Server, clientId: String): Boolean =
    Option(connected.get(server)).exists(_.contains(clientId))

  /** How many times `clientId` has sent a CONNECT to this broker. */
  def connectCount(server: Server, clientId: String): Int =
    Option(connects.get(server)).flatMap(c => Option(c.get(clientId))).map(_.get).getOrElse(0)

  /** Stops the broker, releases its port and fails when a client id connected while another session of it was open. */
  def stop(server: Server): Unit = {
    val hits = Option(takeovers.remove(server)) // None: stopped before (a spec stops the broker its restart replaced)
    hits.foreach(_ => server.stopServer())
    // only a running broker gives its port back: a replacement may already run on it
    if (hits.isDefined) lock.synchronized { claimed = 0 }
    connected.remove(server); connects.remove(server)
    val ids = hits.map(_.asScala.toList.distinct).getOrElse(Nil)
    if (ids.nonEmpty)
      throw new AssertionError(s"MQTT client id connected while a session with it was open (takeover, platform#298): ${ids.mkString(", ")}")
  }

  /** Stops the broker and starts a new one on the same port, as after a crash; the guard of the first one is checked. */
  def restart(server: Server): Server = {
    val port = Port
    try stop(server) finally lock.synchronized { claimed = port }
    start()
  }


  def withBroker[T](f: Server => T): T = {
    val server = start()
    val result = try f(server) catch { case e: Throwable => scala.util.Try(stop(server)); throw e }
    stop(server)
    result
  }
}
