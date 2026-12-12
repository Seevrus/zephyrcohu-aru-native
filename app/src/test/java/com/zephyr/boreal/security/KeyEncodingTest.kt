package com.zephyr.boreal.security

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import java.util.Base64

/**
 * The expected values come from the backend: a key pair made in the BE tests, its PEM, and
 * `DeviceActivationService::fingerprint()` over it. The phone and the server must agree on both.
 */
class KeyEncodingTest {
  private val serverPem =
    "-----BEGIN PUBLIC KEY-----\n" +
      "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE8DN0Uw77VkIa6nqDSlIMbxoZFD+C\n" +
      "YP9nLVD/aNWG0MP8s+Be3F5NXXd/+kqNyXdpBvCa9eYMCqFtvkM8kAkYqA==\n" +
      "-----END PUBLIC KEY-----\n"
  private val serverFingerprint = "C885-5924-6A8D-5DD2"

  private val spki: ByteArray =
    Base64.getMimeDecoder().decode(
      serverPem
        .lineSequence()
        .filterNot { it.startsWith("-----") }
        .joinToString(""),
    )

  @Test
  fun `fingerprint matches the one the server computes`() {
    assertEquals(serverFingerprint, KeyEncoding.fingerprint(spki))
  }

  @Test
  fun `pem has the same shape as the server's`() {
    assertEquals(serverPem, KeyEncoding.publicKeyPem(spki))
  }

  @Test
  fun `signatures are base64 without line breaks`() {
    val encoded = KeyEncoding.base64(ByteArray(200) { it.toByte() })

    assertFalse(encoded.contains("\n"))
    assertEquals(200, Base64.getDecoder().decode(encoded).size)
  }
}
