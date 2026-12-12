package com.zephyr.boreal.security

import java.security.SecureRandom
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
      val mac = keys.hmac(salt + secret.toByteArray(Charsets.UTF_8))
      return Verifier(salt = KeyEncoding.base64(salt), value = KeyEncoding.base64(mac))
    }

    private companion object {
      const val SALT_BYTES = 16
    }
  }
