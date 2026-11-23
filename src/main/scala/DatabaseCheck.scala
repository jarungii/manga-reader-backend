import cats.effect.{IO, IOApp}
import org.typelevel.doobie.implicits.*
import org.typelevel.doobie.*

object DatabaseCheck extends IOApp.Simple {

  override def run: IO[Unit] =
    val program: ConnectionIO[Option[Chapter]] =
      for {
        chapterId <- ChapterRepository.insert(1, 10, "Chapter 10")
        chapter   <- ChapterRepository.findById(chapterId)
      } yield chapter
    Database.transactor.use { xa =>
      program
        .transact(xa)
        .flatMap(opt => IO.println(opt))
    }

}