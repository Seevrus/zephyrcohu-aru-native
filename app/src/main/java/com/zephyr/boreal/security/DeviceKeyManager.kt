package com.zephyr.boreal.security

/**
 * The phone's keys, which never leave the secure hardware: an EC P-256 key pair that proves the
 * phone to the server, and an HMAC key that protects the local PIN/pattern check.
 */
interface DeviceKeyManager {
  /** Makes a new signing key pair, replacing any existing one. */
  fun generateKeyPair()

  fun publicKeyPem(): String

  /** The fingerprint of the public key, as the server computes it. */
  fun fingerprint(): String

  /** A DER-encoded SHA-256 ECDSA signature. */
  fun sign(data: ByteArray): ByteArray

  /** Makes a new HMAC key, replacing any existing one. */
  fun generateHmacKey()

  fun hmac(data: ByteArray): ByteArray

  /** Removes both keys. */
  fun deleteKeys()
}
