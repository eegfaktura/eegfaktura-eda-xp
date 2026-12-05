package at.energydash.domain.dao

import at.energydash.testsupport.TestDb
import org.apache.pekko.actor.typed.ActorSystem
import org.apache.pekko.actor.typed.scaladsl.Behaviors
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec
import slick.jdbc.PostgresProfile.api._

import scala.concurrent.Await
import scala.concurrent.duration._

/** XP-CQ-12: the one pool of the JVM, closed when the application's actor system shuts down. */
class DbSpec extends AnyWordSpec with Matchers {
  "Pool" should {
    "not open a pool just to close it" in {
      noException should be thrownBy new Pool("no.such.settings").close() // opening it would fail
    }
    "close the pool when the actor system shuts down" in {
      TestDb.start()
      // a pool of its own with the settings of Db: the one of Db is shared by every spec of the test JVM
      val pool = new Pool("slick.pgsql.local")
      val system = ActorSystem(Behaviors.empty[Unit], "db-close-on-shutdown")
      try {
        def select = Await.result(pool.config.db.run(sql"select 1".as[Int].head), 10.seconds)
        select shouldBe 1
        pool.closeOnShutdown(system)
        system.terminate()
        Await.ready(system.whenTerminated, 10.seconds)
        an[Exception] should be thrownBy select
      } finally {
        system.terminate()
        pool.close()
      }
    }
  }
}
