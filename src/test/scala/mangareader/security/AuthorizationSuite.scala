package mangareader.security

import cats.effect.{IO, Ref}
import mangareader.{Authorization, TokenClaims}
import mangareader.models.UserRole
import mangareader.models.UserRole.{Moderator, Reader}
import mangareader.requests.RegisterUserRequest
import munit.CatsEffectSuite
import org.http4s.dsl.io.*
import org.http4s.{Response, Status}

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
