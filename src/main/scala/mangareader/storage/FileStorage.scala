package mangareader.storage

import cats.effect.IO
import fs2.Stream
import fs2.io.file.{Files, Flag, Flags, Path}

import java.nio.file.Path as JPath

class FileStorage(storageRoot: JPath) {
  def delete(storageKey: String): IO[Unit] = {
    val filePath = root.resolve(storageKey)
      .normalize()

    if (!filePath.startsWith(root))
      IO.raiseError(new IllegalArgumentException("Invalid storage key"))
    else
      Files[IO]
        .deleteIfExists(Path.fromNioPath(filePath))
        .map(_ => ())
  }

  private val root = storageRoot
    .toAbsolutePath
    .normalize()

  def size(storageKey: String): IO[Long] = {
    val filePath = root
      .resolve(storageKey)
      .normalize()

    if (filePath.startsWith(root))
      Files[IO].size(Path.fromNioPath(filePath))
    else
      IO.raiseError(
        new IllegalArgumentException("Invalid storage key")
      )
  }

  def read(storageKey: String): Stream[IO, Byte] = {
    val filePath = root
      .resolve(storageKey)
      .normalize()

    if (filePath.startsWith(root)) {
      Files[IO]
        .readAll(Path.fromNioPath(filePath))
    } else
      Stream
        .raiseError[IO](
          new IllegalArgumentException("Invalid storage key")
        )
  }

  def write(
             storageKey: String,
             bytes: Stream[IO, Byte]
           ): IO[Unit] = {
    val filePath = root
      .resolve(storageKey)
      .normalize()

    if (!filePath.startsWith(root))
      IO.raiseError(new IllegalArgumentException("Invalid storage key"))
    else {
      val path = Path.fromNioPath(filePath)

      for {
        _ <- Files[IO]
          .createDirectories(
            Path.fromNioPath(filePath
              .getParent)
          )
        _ <- bytes
          .through(
            Files[IO].writeAll(
              path,
              Flags(Flag
                .Write, Flag
                .CreateNew)
            )
          )
          .compile
          .drain
      } yield ()
    }
  }
}
