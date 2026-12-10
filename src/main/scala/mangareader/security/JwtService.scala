package mangareader.security

import cats.effect.IO
import com.auth0.jwt.algorithms.Algorithm
import mangareader.models.UserRole
import com.auth0.jwt.JWT
import java.time.Instant
import java.util.Date

final class JwtService(secret: String) {

  private val issuer = "manga-reader"

  private val secretBytes =
    java.util
      .Base64
      .getDecoder
      .decode(secret)

  private val algorithm: Algorithm =
    Algorithm.HMAC256(secretBytes)

  def createAccessToken(
                         userId: Long,
                         role: UserRole
                       ): IO[String] =
    IO.delay{
      val now = Instant.now()
      val expiresAt = now.plusSeconds(30 * 60)
      JWT.create()
        .withIssuer(issuer)
        .withSubject(userId
          .toString)
        .withClaim("role", role.toJwt)
        .withIssuedAt(Date.from(now))
        .withExpiresAt(Date.from(expiresAt))
        .sign(algorithm)
    }


  def verifyAccessToken(
                         token: String
                       ): IO[Either[JwtError, TokenClaims]] = ???
}