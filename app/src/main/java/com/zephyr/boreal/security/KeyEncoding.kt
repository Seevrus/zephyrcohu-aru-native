package com.zephyr.boreal.security

import java.security.MessageDigest
import java.util.Base64

/**
 * How the phone shows its key to the server. The backend computes the same fingerprint over the
 * same bytes, so both sides show the approver and the user the same value.
 */
object KeyEncoding {
  private const val PEM_LINE_LENGTH = 64
  private const val FINGERPRINT_HEX_CHARS = 16
  private const val FINGERPRINT_GROUP = 4

  /** The public key (X.509 SubjectPublicKeyInfo, DER) in PEM form. */
  fun publicKeyPem(spki: ByteArray): String {
    val body = Base64.getMimeEncoder(PEM_LINE_LENGTH, "\n".toByteArray()).encodeToString(spki)
    return "-----BEGIN PUBLIC KEY-----\n$body\n-----END PUBLIC KEY-----\n"
  }

  /** The first 16 hex characters of SHA-256 over the DER key, upper case, in groups of 4. */
  fun fingerprint(spki: ByteArray): String =
    MessageDigest
      .getInstance("SHA-256")
      .digest(spki)
      .joinToString("") { "%02X".format(it) }
      .take(FINGERPRINT_HEX_CHARS)
      .chunked(FINGERPRINT_GROUP)
      .joinToString("-")

  /** Base64 on one line, as the server expects a signature. */
  fun base64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
}
