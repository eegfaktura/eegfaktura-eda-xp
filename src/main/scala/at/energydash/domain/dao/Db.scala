package at.energydash.domain.dao

import com.github.tminglei.slickpg.json.PgJsonExtensions
import com.github.tminglei.slickpg._
import org.apache.pekko.Done
import org.apache.pekko.actor.CoordinatedShutdown
import org.apache.pekko.actor.typed.ActorSystem
import slick.basic.DatabaseConfig
import slick.jdbc.PostgresProfile

import scala.concurrent.Future

/** The one connection pool of the JVM (XP-CQ-12), from the Slick settings at `path`. */
object Db extends Pool("slick.pgsql.local")

/** A connection pool that opens on first use and is closed by [[close]]; only [[Db]] (and its spec) creates one. */
class Pool private[dao] (path: String) {
  @volatile private var created = false

  lazy val config: DatabaseConfig[PostgresProfile] = {
    created = true
    DatabaseConfig.forConfig[PostgresProfile](path)
  }

  /** Closes the pool if it was ever used; a process that never used it does not open one to close it. */
  def close(): Unit = if (created) config.db.close()

  /** Closes the pool when `system` shuts down, after the services have stopped. */
  def closeOnShutdown(system: ActorSystem[_]): Unit =
    CoordinatedShutdown(system).addTask(CoordinatedShutdown.PhaseBeforeActorSystemTerminate, "close-database-pool") { () =>
      Future { close(); Done }(system.executionContext)
    }
}

trait PostgresProfiler
  extends ExPostgresProfile
    with PgArraySupport
    with PgRangeSupport
    with PgDateSupport
    with PgDate2Support
    with PgSearchSupport
    with PgCirceJsonSupport
    with PgEnumSupport {

  override val pgjson = "jsonb"

  override val api: MyAPI.type = MyAPI

  object MyAPI
    extends ExtPostgresAPI
      with ArrayImplicits
      with SimpleDateTimeImplicits
      with SearchImplicits
      with SearchAssistants
      with JsonImplicits

}

object PostgresProfiler extends PostgresProfiler with PgJsonExtensions