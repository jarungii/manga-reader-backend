
package mangareader.routes

import cats.effect.{IO, Resource}
import fs2.Stream
import io.circe.Json
import mangareader.database.TestDatabase
import mangareader.models.UserRole.Moderator
import mangareader.repository.{ChapterRepository, MangaRepository}
import mangareader.security.JwtService
import mangareader.storage.FileStorage
import munit.CatsEffectSuite
import org.http4s.headers.Authorization
import org.http4s.circe.CirceEntityCodec.circeEntityDecoder
import org.http4s.implicits.*
import org.http4s.{AuthScheme, Credentials, Header, Method, Request, Status, Uri}
import org.typelevel.ci.CIString
import org.typelevel.doobie.hikari.HikariTransactor
import org.typelevel.doobie.syntax.all.*

import java.nio.file.{Files, Path}
import scala.jdk.CollectionConverters.*

class ChapterPageRoutesSuite extends CatsEffectSuite {

  private val jwtSecret =
    "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="

  private val jwtService = new JwtService(jwtSecret)
  private val jwtAuthenticator = new JwtAuthenticator(jwtService)

  private val pngBytes = Array[Byte](
    0x89.toByte,
    0x50.toByte,
    0x4e.toByte,
    0x47.toByte,
    0x0d.toByte,
    0x0a.toByte,
    0x1a.toByte,
    0x0a.toByte,
    0x00.toByte,
    0x00.toByte,
    0x00.toByte,
    0x00.toByte
  )

  private val jpegBytes = Array[Byte](
    0xff.toByte,
    0xd8.toByte,
    0xff.toByte,
    0xe0.toByte,
    0x00.toByte,
    0x10.toByte,
    0x4a.toByte,
    0x46.toByte,
    0x49.toByte,
    0x46.toByte,
    0x00.toByte,
    0x01.toByte
  )

  private def authHeader(token: String) =
    Authorization(
      Credentials.Token(AuthScheme.Bearer, token)
    )

  private def pagesUri(mangaId: Long, chapterId: Long): Uri =
    uri"/api/manga" / mangaId.toString /
      "chapters" / chapterId.toString / "pages"

  private def pageUri(
                       mangaId: Long,
                       chapterId: Long,
                       pageNumber: Int
                     ): Uri =
    pagesUri(mangaId, chapterId) / pageNumber.toString

  private def seedChapter(
                           xa: HikariTransactor[IO]
                         ): IO[(Long, Long)] =
    for {
      mangaId <- MangaRepository
        .insert("Page Test Manga", None)
        .transact(xa)

      chapterId <- ChapterRepository
        .insert(mangaId, 1, "Chapter 1")
        .transact(xa)

    } yield (mangaId, chapterId)

  private def deleteRecursively(path: Path): IO[Unit] =
    IO.blocking {
      if (Files.exists(path)) {
        val paths = Files.walk(path)

        try {
          paths.iterator()
            .asScala
            .toList
            .reverse
            .foreach(p => Files.deleteIfExists(p))
        } finally {
          paths.close()
        }
      }
    }

  private def withStorage[A](
                              test: FileStorage => IO[A]
                            ): IO[A] =
    Resource
      .make(
        IO.blocking(
          Files.createTempDirectory("manga-reader-pages-test")
        )
      )(deleteRecursively)
      .use(path => test(new FileStorage(path)))

  private def multipartRequest(
                                method: Method,
                                uri: Uri,
                                token: String,
                                bytes: Array[Byte],
                                contentType: String
                              ): Request[IO] = {

    val boundary = "manga-reader-test-boundary"

    val prefix = (
      s"--$boundary\r\n" +
        "Content-Disposition: form-data; name=\"file\"; filename=\"page\"\r\n" +
        s"Content-Type: $contentType\r\n\r\n"
      ).getBytes("UTF-8")

    val suffix =
      s"\r\n--$boundary--\r\n".getBytes("UTF-8")

    val body = prefix ++ bytes ++ suffix

    Request[IO](
      method = method,
      uri = uri
    )
      .withBodyStream(Stream.emits(body).covary[IO])
      .putHeaders(
        Header.Raw(
          CIString("Content-Type"),
          s"multipart/form-data; boundary=$boundary"
        ),
        authHeader(token)
      )
  }

  test("POST uploads page and GET returns its contents") {
    TestDatabase.withCleanDatabase { xa =>
      withStorage { storage =>

        val app = ChapterPageRoutes
          .routes(xa, storage, jwtAuthenticator)
          .orNotFound

        for {
          (mangaId, chapterId) <- seedChapter(xa)

          token <- jwtService.createAccessToken(1L, Moderator)

          uploadResponse <- app.run(
            multipartRequest(
              Method.POST,
              pageUri(mangaId, chapterId, 1),
              token,
              pngBytes,
              "image/png"
            )
          )

          pagesResponse <- app.run(
            Request[IO](
              method = Method.GET,
              uri = pagesUri(mangaId, chapterId)
            )
          )

          pagesJson <- pagesResponse.as[Json]

          getResponse <- app.run(
            Request[IO](
              method = Method.GET,
              uri = pageUri(mangaId, chapterId, 1)
            )
          )

          downloadedBytes <- getResponse.body.compile.toVector

        } yield {
          assertEquals(uploadResponse.status, Status.Created)
          assertEquals(pagesResponse.status, Status.Ok)
          assertEquals(pagesJson, Json.arr(Json.fromInt(1)))
          assertEquals(getResponse.status, Status.Ok)
          assertEquals(downloadedBytes, pngBytes.toVector)
        }
      }
    }
  }

  test("PUT replaces existing page contents") {
    TestDatabase.withCleanDatabase { xa =>
      withStorage { storage =>

        val app = ChapterPageRoutes
          .routes(xa, storage, jwtAuthenticator)
          .orNotFound

        for {
          (mangaId, chapterId) <- seedChapter(xa)

          token <- jwtService.createAccessToken(1L, Moderator)

          uploadResponse <- app.run(
            multipartRequest(
              Method.POST,
              pageUri(mangaId, chapterId, 1),
              token,
              pngBytes,
              "image/png"
            )
          )

          updateResponse <- app.run(
            multipartRequest(
              Method.PUT,
              pageUri(mangaId, chapterId, 1),
              token,
              jpegBytes,
              "image/jpeg"
            )
          )

          getResponse <- app.run(
            Request[IO](
              method = Method.GET,
              uri = pageUri(mangaId, chapterId, 1)
            )
          )

          downloadedBytes <- getResponse.body.compile.toVector

        } yield {
          assertEquals(uploadResponse.status, Status.Created)
          assertEquals(updateResponse.status, Status.Ok)
          assertEquals(getResponse.status, Status.Ok)
          assertEquals(downloadedBytes, jpegBytes.toVector)
        }
      }
    }
  }

  test("DELETE removes page and subsequent GET returns NotFound") {
    TestDatabase.withCleanDatabase { xa =>
      withStorage { storage =>

        val app = ChapterPageRoutes
          .routes(xa, storage, jwtAuthenticator)
          .orNotFound

        for {
          (mangaId, chapterId) <- seedChapter(xa)

          token <- jwtService.createAccessToken(1L, Moderator)

          uploadResponse <- app.run(
            multipartRequest(
              Method.POST,
              pageUri(mangaId, chapterId, 1),
              token,
              pngBytes,
              "image/png"
            )
          )

          deleteRequest = Request[IO](
            method = Method.DELETE,
            uri = pageUri(mangaId, chapterId, 1)
          ).putHeaders(authHeader(token))

          deleteResponse <- app.run(deleteRequest)

          getResponse <- app.run(
            Request[IO](
              method = Method.GET,
              uri = pageUri(mangaId, chapterId, 1)
            )
          )

          pagesResponse <- app.run(
            Request[IO](
              method = Method.GET,
              uri = pagesUri(mangaId, chapterId)
            )
          )

          pagesJson <- pagesResponse.as[Json]

        } yield {
          assertEquals(uploadResponse.status, Status.Created)
          assertEquals(deleteResponse.status, Status.NoContent)
          assertEquals(getResponse.status, Status.NotFound)
          assertEquals(pagesJson, Json.arr())
        }
      }
    }
  }

  test("GET nonexistent page returns NotFound") {
    TestDatabase.withCleanDatabase { xa =>
      withStorage { storage =>

        val app = ChapterPageRoutes
          .routes(xa, storage, jwtAuthenticator)
          .orNotFound

        for {
          (mangaId, chapterId) <- seedChapter(xa)

          response <- app.run(
            Request[IO](
              method = Method.GET,
              uri = pageUri(mangaId, chapterId, 100)
            )
          )

        } yield {
          assertEquals(response.status, Status.NotFound)
        }
      }
    }
  }
}
