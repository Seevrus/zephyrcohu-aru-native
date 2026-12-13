package com.zephyr.boreal.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject

/**
 * What lets the phone check a PIN or pattern without the network: HMAC-SHA256 over `salt ‖ secret`
 * with a key that never leaves the secure hardware, so the stored value cannot be brute-forced
 * off the device.
 */
class LocalVerifier
  @Inject
  constructor(
    private val keys: DeviceKeyManager,
  ) {
    data class Verifier(
      val salt: String,
      val value: String,
    )

    private val random = SecureRandom()

    /** Makes a new HMAC key and the verifier of [secret] (digits 1-9 or 0-9, as typed or drawn). */
    fun create(secret: String): Verifier {
      keys.generateHmacKey()
      val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
      return Verifier(salt = KeyEncoding.base64(salt), value = KeyEncoding.base64(mac(salt, secret)))
    }

    /** Whether [secret] is the one the verifier was made from. False if anything is unreadable. */
    fun matches(
      secret: String,
      salt: String,
      value: String,
    ): Boolean =
      runCatching {
        val decoder = Base64.getDecoder()
        MessageDigest.isEqual(mac(decoder.decode(salt), secret), decoder.decode(value))
      }.getOrDefault(false)

    private fun mac(
      salt: ByteArray,
      secret: String,
    ): ByteArray = keys.hmac(salt + secret.toByteArray(Charsets.UTF_8))

    private companion object {
      const val SALT_BYTES = 16
    }
  }
