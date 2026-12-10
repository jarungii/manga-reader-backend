package mangareader.models

import org.typelevel.doobie.util.meta.Meta

enum UserRole {
  case Reader, Moderator
  def toDb: String = this match {
    case UserRole.Reader => "reader"
    case UserRole.Moderator => "moderator"
  }

  def toJwt: String = this match {
    case Reader => "reader"
    case Moderator => "moderator"
  }
}

object UserRole {
  def fromDb(value: String): Either[String, UserRole] =
    value match {
      case "reader" => Right(UserRole.Reader)
      case "moderator" => Right(UserRole.Moderator)
      case other => Left(s"Unknown user role: $other")
    }


  given Meta[UserRole] =
    Meta[String].timap[UserRole](
      value =>
        UserRole.fromDb(value)
          .fold(
            error => throw new IllegalArgumentException(error),
            identity
          )
    )(_.toDb)
}