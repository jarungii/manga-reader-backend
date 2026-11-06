val scala3Version = "3.10.0"
val http4sVersion = "0.23.38"

lazy val root = project
  .in(file("."))
  .settings(
    name := "manga-reader",
    version := "0.1.0-SNAPSHOT",

    scalaVersion := scala3Version,

    libraryDependencies ++= Seq(
      "org.typelevel" %% "cats-effect" % "3.7.1",
      "org.http4s" %% "http4s-ember-server" % http4sVersion,
      "org.http4s" %% "http4s-dsl" % http4sVersion,
      "org.scalameta" %% "munit" % "1.3.6" % Test
    )
  )
