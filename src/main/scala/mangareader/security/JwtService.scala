package mangareader.security

import cats.effect.IO
import com.auth0.jwt.algorithms.Algorithm
import mangareader.models.UserRole
import com.auth0.jwt.JWT

import java.time.Instant
import java.util.Date
import com.auth0.jwt.JWTVerifier
import com.auth0.jwt.exceptions.JWTVerificationException
import mangareader.security.JwtError.InvalidClaims

final class JwtService(secret: String) {
  private val issuer = "manga-reader"
  private val secretBytes =
    java.util.Base64.getDecoder
      .decode(secret)
  private val algorithm: Algorithm =
    Algorithm.HMAC256(secretBytes)
  private val verifier: JWTVerifier =
    JWT
      .require(algorithm)
      .withIssuer(issuer)
      .withClaimPresence("sub")
      .withClaimPresence("role")
      .withClaimPresence("iat")
      .withClaimPresence("exp")
      .build()

  def createAccessToken(
      userId: Long,
      role: UserRole
  ): IO[String] =
    IO.delay {
      val now = Instant.now()
      val expiresAt = now.plusSeconds(30 * 60)
      JWT
        .create()
        .withIssuer(issuer)
        .withSubject(userId.toString)
        .withClaim("role", role.toJwt)
        .withIssuedAt(Date.from(now))
        .withExpiresAt(Date.from(expiresAt))
        .sign(algorithm)
    }

  def verifyAccessToken(
      token: String
  ): IO[Either[JwtError, TokenClaims]] = {
    IO.delay(verifier.verify(token)).attempt.flatMap {
      case Left(_: JWTVerificationException) =>
        IO.pure(Left(JwtError.InvalidToken))
      case Left(error) => IO.raiseError(error)
      case Right(decodedJwt) =>
        (
          Option(decodedJwt.getSubject).flatMap(_.toLongOption).filter(_ > 0),
          Option(decodedJwt.getClaim("role").asString())
            .flatMap(value => UserRole.fromDb(value).toOption)
        ) match {

          case (Some(id), Some(role)) =>
            IO.pure(Right(TokenClaims(id, role)))

          case _ => IO.pure(Left(InvalidClaims))
        }
    }
  }
}
