package at.energydash.actors.http

import org.apache.pekko.actor.typed.ActorSystem
import org.apache.pekko.http.scaladsl.Http
import org.apache.pekko.http.scaladsl.model._
import org.apache.pekko.http.scaladsl.model.headers.RawHeader
import at.energydash.config.Config
import org.slf4j.{Logger, LoggerFactory}
import scalaxb.HttpClientsAsync

import java.net.URI
import scala.concurrent.{ExecutionContext, Future}

trait PekkoHttpHandler extends PekkoHttpClients {
  def sendRequest(httpRequest: HttpRequest)(implicit actorSystem: ActorSystem[_]): Future[HttpResponse] = {
    Http().singleRequest(httpRequest)
  }
}

trait PekkoHttpClients extends HttpClientsAsync { this: PekkoHttpHandler =>
  implicit def actorSystem: ActorSystem[_]
  implicit def ec: ExecutionContext

  val httpClient: PekkoHttpClient = new PekkoHttpClient {}

  val logger: Logger = LoggerFactory.getLogger(this.getClass)

  private val kepServerUrl = Uri(Config.edaKepServer.getString("url"))

  trait PekkoHttpClient extends HttpClient {
    override def request(in: String, address: URI, headers: Map[String, String])(implicit ec: ExecutionContext): Future[String] = {
      logger.debug(s"SOAP request to KEP: ${in.length} characters")
      val r = HttpRequest(
        method = HttpMethods.POST,
        uri = kepServerUrl,
        entity = HttpEntity(ContentTypes.`text/xml(UTF-8)`, in),
        headers = headers.filter(h => h._1 != "Content-Type").map(h => RawHeader(h._1, h._2)).toSeq
      )
      sendRequest(r).map(r => r.status match {
        case StatusCodes.OK => in
        case StatusCodes.Accepted => in
        case _ => throw new RuntimeException(s"Bad Response from EDA Adapter ${r.status}")
      })
    }
  }
}