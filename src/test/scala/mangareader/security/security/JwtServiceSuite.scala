package mangareader.security.security

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm

import java.nio.charset.StandardCharsets
import java.time.Instant
import java.util.{Base64, Date}
import mangareader.models.UserRole
import mangareader.security.{JwtError, JwtService, TokenClaims}
import munit.CatsEffectSuite

class JwtServiceSuite extends CatsEffectSuite {

  private def encodeSecret(value: String): String =
    Base64.getEncoder.encodeToString(
      value.getBytes(StandardCharsets.UTF_8)
    )

  private val secret =
    encodeSecret("0123456789abcdef0123456789abcdef")

  private val jwtService = new JwtService(secret)

  private val algorithm =
    Algorithm.HMAC256(Base64.getDecoder.decode(secret))

  private val issuer = "manga-reader"

  private def createToken(
                           subject: String,
                           role: String,
                           issuedAt: Instant,
                           expiresAt: Instant
                         ): String =
    JWT.create()
      .withIssuer(issuer)
      .withSubject(subject)
      .withClaim("role", role)
      .withIssuedAt(Date.from(issuedAt))
      .withExpiresAt(Date.from(expiresAt))
      .sign(algorithm)

  test("Reader token can be created and verified") {
    for {
      token <- jwtService.createAccessToken(1L, UserRole.Reader)
      result <- jwtService.verifyAccessToken(token)
    } yield assertEquals(
      result,
      Right(TokenClaims(1L, UserRole.Reader))
    )
  }

  test("Moderator token can be created and verified") {
    for {
      token <- jwtService.createAccessToken(2L, UserRole.Moderator)
      result <- jwtService.verifyAccessToken(token)
    } yield assertEquals(
      result,
      Right(TokenClaims(2L, UserRole.Moderator))
    )
  }

  test("Malformed token is rejected") {
    jwtService.verifyAccessToken("not-a-jwt").map { result =>
      assertEquals(result, Left(JwtError.InvalidToken))
    }
  }

  test("Token signed with another secret is rejected") {
    val anotherSecret =
      encodeSecret("fedcba9876543210fedcba9876543210")

    val anotherJwtService = new JwtService(anotherSecret)

    for {
      token <- anotherJwtService.createAccessToken(1L, UserRole.Reader)
      result <- jwtService.verifyAccessToken(token)
    } yield assertEquals(
      result,
      Left(JwtError.InvalidToken)
    )
  }

  test("Expired token is rejected") {
    val now = Instant.now()

    val token = createToken(
      "1",
      "reader",
      now.minusSeconds(3600),
      now.minusSeconds(1800)
    )

    jwtService.verifyAccessToken(token).map { result =>
      assertEquals(result, Left(JwtError.InvalidToken))
    }
  }

  test("Invalid user ID is rejected") {
    val now = Instant.now()

    val token = createToken(
      "not-a-number",
      "reader",
      now.minusSeconds(60),
      now.plusSeconds(300)
    )

    jwtService.verifyAccessToken(token).map { result =>
      assertEquals(result, Left(JwtError.InvalidClaims))
    }
  }

  test("Unknown role is rejected") {
    val now = Instant.now()

    val token = createToken(
      "1",
      "administrator",
      now.minusSeconds(60),
      now.plusSeconds(300)
    )

    jwtService.verifyAccessToken(token).map { result =>
      assertEquals(result, Left(JwtError.InvalidClaims))
    }
  }
}