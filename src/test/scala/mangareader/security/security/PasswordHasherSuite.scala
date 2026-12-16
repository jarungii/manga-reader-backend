
package mangareader.security.security

import mangareader.security.PasswordHasher
import munit.CatsEffectSuite

class PasswordHasherSuite extends CatsEffectSuite {

  private val password = "mySecretPassword123"

  test("Hash does not expose original password") {
    for {
      hash <- PasswordHasher.hash(password)
    } yield assert(hash != password)
  }

  test("Verify accepts correct password") {
    for {
      hash <- PasswordHasher.hash(password)
      result <- PasswordHasher.verify(password, hash)
    } yield assertEquals(result, true)
  }

  test("Verify rejects incorrect password") {
    for {
      hash <- PasswordHasher.hash(password)
      result <- PasswordHasher.verify("wrongPassword123", hash)
    } yield assertEquals(result, false)
  }

  test("Hash generates different hashes for same password") {
    for {
      firstHash <- PasswordHasher.hash(password)
      secondHash <- PasswordHasher.hash(password)
    } yield assert(firstHash != secondHash)
  }
}
