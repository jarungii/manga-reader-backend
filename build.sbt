val scala3Version = "3.10.0"
val http4sVersion = "0.23.38"
val circeVersion = "0.14.17"
val doobieVersion = "1.0.0-RC13"
val flywayVersion = "13.15.0"
val postgresqlVersion = "42.7.14"

lazy val root = project
  .in(file("."))
  .settings(
    name := "manga-reader",
    version := "0.1.0-SNAPSHOT",

    scalaVersion := scala3Version,

    libraryDependencies ++= Seq(
      // Flyway
      "org.flywaydb" % "flyway-core" % flywayVersion,
      "org.flywaydb" % "flyway-database-postgresql" % flywayVersion,

      // PostgreSQL JDBC driver
      "org.postgresql" % "postgresql" % postgresqlVersion,

      "org.typelevel" %% "doobie-core" % doobieVersion,
      "org.typelevel" %% "doobie-postgres" % doobieVersion,
      "org.typelevel" %% "doobie-hikari" % doobieVersion,

      "io.circe" %% "circe-core" % circeVersion,
      "io.circe" %% "circe-generic" % circeVersion,
      "io.circe" %% "circe-parser" % circeVersion,

      "org.slf4j" % "slf4j-simple" % "1.7.36",
      "org.typelevel" %% "cats-effect" % "3.7.1",

      "org.http4s" %% "http4s-ember-server" % http4sVersion,
      "org.http4s" %% "http4s-dsl" % http4sVersion,
      "org.http4s" %% "http4s-circe" % http4sVersion,

      "org.scalameta" %% "munit" % "1.3.6" % Test,

      "com.auth0" % "java-jwt" % "4.6.2",
      "org.typelevel" %% "munit-cats-effect" % "2.2.1" % Test,

      "de.mkammerer" % "argon2-jvm" % "2.12"
    )

  )
