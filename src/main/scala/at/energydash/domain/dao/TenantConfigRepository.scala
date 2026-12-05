package at.energydash.domain.dao

import slick.basic.DatabaseConfig
import slick.jdbc.PostgresProfile

import scala.concurrent.{ExecutionContext, Future}

class SlickTenantConfigRepository(databaseConfig: DatabaseConfig[PostgresProfile])(implicit ec: ExecutionContext)
  extends TenentConfigTable {

  import PostgresProfiler.api._

  def allActivated(cType: Option[String] = None): Future[Seq[TenantConfig]] = {
    val q = tenantConfigs.filter(c => c.active === true)
    val qq = cType match {
      case Some(t) => q.filter(_.cType=== t)
      case _ => q
    }
    databaseConfig.db.run(qq.result)
  }

  def create(tenantConfig: TenantConfig): Future[TenantConfig] = upsert(tenantConfig).map(_.head)

  def update(tenantConfig: TenantConfig): Future[Option[TenantConfig]] = upsert(tenantConfig)

  private def upsert(tenantConfig: TenantConfig): Future[Option[TenantConfig]] =
    databaseConfig.db.run((tenantConfigs returning tenantConfigs).insertOrUpdate(tenantConfig))
}

