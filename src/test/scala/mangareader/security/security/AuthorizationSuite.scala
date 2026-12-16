package mangareader.security.security

import cats.effect.{IO, Ref}
import mangareader.models.UserRole.{Moderator, Reader}
import mangareader.security.{Authorization, TokenClaims}
import munit.CatsEffectSuite
import org.http4s.Status
import org.http4s.dsl.io.*

class AuthorizationSuite extends CatsEffectSuite {
  test("Moderator can perform moderator actions") {
    val claims = TokenClaims(1L, Moderator)
    for {
      ref <- Ref.of[IO, Boolean](false)
      response <- Authorization.moderatorOnly(claims) {
        ref.set(true) *> Ok("Success")
      }
      executed <- ref.get
    } yield {
      assertEquals(response.status, Status.Ok)
      assertEquals(executed, true)
    }
  }

  test("Reader cannot execute moderator action") {
    val claims = TokenClaims(1L, Reader)
    for {
      ref <- Ref.of[IO, Boolean](false)
      response <- Authorization.moderatorOnly(claims) {
        ref.set(true) *> Ok("Success")
      }
      result <- ref.get
    } yield {
      assertEquals(response.status, Status.Forbidden)
      assertEquals(result, false)
    }
  }

}
