package com.zephyr.boreal.security

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Base64

class LocalVerifierTest {
  private val keys = FakeDeviceKeyManager()
  private val verifier = LocalVerifier(keys)

  @Test
  fun `the verifier is the HMAC of salt followed by the secret`() {
    val created = verifier.create("246810")

    val salt = Base64.getDecoder().decode(created.salt)
    val expected = keys.hmac(salt + "246810".toByteArray())
    assertEquals(KeyEncoding.base64(expected), created.value)
  }

  @Test
  fun `a different secret gives a different verifier`() {
    val first = verifier.create("246810")
    val sameSaltOtherSecret =
      KeyEncoding.base64(
        keys.hmac(Base64.getDecoder().decode(first.salt) + "246811".toByteArray()),
      )

    assertNotEquals(first.value, sameSaltOtherSecret)
  }

  @Test
  fun `every verifier gets its own salt`() {
    assertNotEquals(verifier.create("246810").salt, verifier.create("246810").salt)
  }

  @Test
  fun `only the secret it was made from passes the check`() {
    val created = verifier.create("246810")

    assertTrue(verifier.matches("246810", created.salt, created.value))
    assertFalse(verifier.matches("246811", created.salt, created.value))
  }

  @Test
  fun `a broken stored value never passes`() {
    verifier.create("246810")

    assertFalse(verifier.matches("246810", "not base64 !", "neither !"))
  }
}
