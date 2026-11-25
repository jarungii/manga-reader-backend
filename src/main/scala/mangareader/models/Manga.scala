package mangareader.models

import io.circe.Encoder
import io.circe.generic.semiauto.deriveEncoder

import java.beans

case class Manga(id: Long, title: String, description: Option[String])

object Manga {
  given Encoder[Manga] = deriveEncoder[Manga]
}
