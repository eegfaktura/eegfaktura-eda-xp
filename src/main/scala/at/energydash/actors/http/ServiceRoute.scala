package at.energydash.actors.http

import org.apache.pekko.actor.typed.{ActorSystem, Scheduler}
import org.apache.pekko.http.scaladsl.model.{Multipart, StatusCodes}
import org.apache.pekko.http.scaladsl.server.Directives._
import org.apache.pekko.http.scaladsl.server.Route
import org.apache.pekko.util.Timeout
import at.energydash.service.FileService
import org.slf4j.{Logger, LoggerFactory}

import scala.concurrent.ExecutionContextExecutor
import scala.concurrent.duration.{DurationInt, FiniteDuration}

class ServiceRoute(fileService: FileService, maxBodyBytes: Long)(implicit val system: ActorSystem[_]) {


  implicit val timeout: Timeout = 3.seconds
  implicit val scheduler: Scheduler = system.scheduler
  implicit val ec: ExecutionContextExecutor = system.executionContext

  private val logger: Logger = LoggerFactory.getLogger(this.getClass)
  private val bodyLimit = new BodySizeLimit(maxBodyBytes, logger, "Admin upload")

  val adminRoutes: Route =
    pathPrefix("admin") {
      concat (
        path("upload") {
          post {
            // read completely first: an upload above the limit publishes none of its parts
            (bodyLimit.directive & toStrictEntity(ServiceRoute.UploadReadTimeout, maxBodyBytes)) {
              optionalHeaderValueByName("ecId") { ecId =>
                entity(as[Multipart.FormData]) { formData =>
                  onSuccess(fileService.handleUpload(formData, ecId)) { results =>
                    complete(StatusCodes.Created)
                  }
                }
              }
            }
          }
          }
      )
    }

}

object ServiceRoute {
  /** The paths of [[ServiceRoute.adminRoutes]], for the access line. */
  val Templates: Set[String] = Set("/admin/upload")

  /** Time to receive an upload completely; the server's request-timeout (20 s default) still applies. */
  val UploadReadTimeout: FiniteDuration = 60.seconds
}
