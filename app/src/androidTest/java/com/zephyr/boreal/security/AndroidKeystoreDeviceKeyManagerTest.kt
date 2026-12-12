package com.zephyr.boreal.security

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** The real Android Keystore: what the JVM tests can only fake. Needs a device or an emulator. */
class AndroidKeystoreDeviceKeyManagerTest {
  private val manager = AndroidKeystoreDeviceKeyManager()

  @After
  fun cleanUp() = manager.deleteKeys()

  private fun parsePem(pem: String): PublicKey {
    val body = pem.lineSequence().filterNot { it.startsWith("-----") }.joinToString("")
    return KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getMimeDecoder().decode(body)))
  }

  @Test
  fun aSignatureVerifiesWithTheKeyThatWasPublished() {
    manager.generateKeyPair()
    val data = "7:12345678".toByteArray()

    val signature = manager.sign(data)

    val verified =
      Signature
        .getInstance("SHA256withECDSA")
        .apply {
          initVerify(parsePem(manager.publicKeyPem()))
          update(data)
        }.verify(signature)
    assertTrue(verified)
  }

  @Test
  fun theKeyIsAnEcP256KeyInPemForm() {
    manager.generateKeyPair()

    val pem = manager.publicKeyPem()

    assertTrue(pem.startsWith("-----BEGIN PUBLIC KEY-----\n"))
    assertTrue(pem.endsWith("-----END PUBLIC KEY-----\n"))
    assertEquals("EC", parsePem(pem).algorithm)
  }

  @Test
  fun theFingerprintHasTheShapeTheServerUses() {
    manager.generateKeyPair()

    val fingerprint = manager.fingerprint()

    assertTrue(Regex("[0-9A-F]{4}(-[0-9A-F]{4}){3}").matches(fingerprint))
    assertEquals(KeyEncoding.fingerprint(parsePem(manager.publicKeyPem()).encoded), fingerprint)
  }

  @Test
  fun generatingAgainReplacesTheKey() {
    manager.generateKeyPair()
    val first = manager.fingerprint()

    manager.generateKeyPair()

    assertNotEquals(first, manager.fingerprint())
  }

  @Test
  fun theHmacIsStableForOneKeyAndChangesWithANewOne() {
    manager.generateHmacKey()
    val data = "salt+246810".toByteArray()

    val first = manager.hmac(data)
    assertArrayEquals(first, manager.hmac(data))

    manager.generateHmacKey()
    assertFalse(first.contentEquals(manager.hmac(data)))
  }

  @Test
  fun deletingTheKeysRemovesBoth() {
    manager.generateKeyPair()
    manager.generateHmacKey()

    manager.deleteKeys()

    assertThrows(IllegalStateException::class.java) { manager.publicKeyPem() }
    assertThrows(Exception::class.java) { manager.hmac("x".toByteArray()) }
  }
}
