package requests

import cats.effect.IO
import cats.syntax.all.*
import mangareader.requests.RegisterUserRequest
import munit.CatsEffectSuite

class RegisterUserRequestSuite extends CatsEffectSuite {
  test("Valid registration request is normalized") {
    val registerUserRequest =
      RegisterUserRequest("  Alice ", "  alIcE-MAil@gmail.com ", "Secret123456")
    IO {
      val result = registerUserRequest.validate.toEither
      result match {
        case Right(value) => {
          assertEquals(value.username, "Alice")
          assertEquals(value.email, "alice-mail@gmail.com")
        }
        case Left(errors) =>
          fail(s"Expected valid request, got: ${errors.toList.mkString(", ")}")
      }
    }
  }

  test("Nonvalid request doesn't validate") {
    val request = RegisterUserRequest("a", "b", "c")
    IO {
      val result = request.validate.toEither
      result match {
        case Right(value) => fail(s"Expected invalid request, got: $value")
        case Left(errors) =>
          assertEquals(
            errors.toList,
            List(
              "Username must contain 3–50 characters",
              "email is invalid",
              "password must contain 12-128 characters"
            )
          )
      }
    }
  }


  test("Username validation is correct") {
    def request(username: String): RegisterUserRequest =
      RegisterUserRequest(
        username,
        "some-email@gmail.com",
        "mySecret123456"
      )

    val tooShort = request("a" * 2)
    val justThree = request("a" * 3)
    val justFifty = request("a" * 50)
    val tooLong = request("a" * 51)
    val withSpaces = request("  Alice  ")
    val onlySpaces = request("   ")
    val empty = request("")

    assert(tooShort.validate.isInvalid)
    assert(justThree.validate.isValid)
    assert(justFifty.validate.isValid)
    assert(tooLong.validate.isInvalid)

    assertEquals(
      withSpaces.validate.toOption.map(_.username),
      Some("Alice")
    )

    assert(onlySpaces.validate.isInvalid)
    assert(empty.validate.isInvalid)
  }


}
