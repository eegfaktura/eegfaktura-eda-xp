package at.energydash.domain.dao

import slick.basic.DatabaseConfig
import slick.jdbc.PostgresProfile

import scala.concurrent.{ExecutionContext, Future}

class SlickEmailOutboxRepository(databaseConfig: DatabaseConfig[PostgresProfile])(implicit ec: ExecutionContext)
  extends EmailOutboxTable {

  import PostgresProfiler.api._

  def create(email: EmailOutbox): Future[Int] = {
    val q = emailOutboxs += email
    databaseConfig.db.run(q)
  }
}

