package com.zephyr.boreal.security

import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Real EC and HMAC keys in memory, so signatures can be verified in plain JVM tests. */
class FakeDeviceKeyManager : DeviceKeyManager {
  private var keyPair: java.security.KeyPair? = null
  private var hmacKey: ByteArray? = null
  var generatedKeyPairs = 0
    private set
  var deleted = 0
    private set

  override fun generateKeyPair() {
    keyPair =
      KeyPairGenerator
        .getInstance("EC")
        .apply { initialize(ECGenParameterSpec("secp256r1")) }
        .generateKeyPair()
    generatedKeyPairs++
  }

  val publicKey get() = checkNotNull(keyPair).public

  override fun publicKeyPem(): String = KeyEncoding.publicKeyPem(publicKey.encoded)

  override fun fingerprint(): String = KeyEncoding.fingerprint(publicKey.encoded)

  override fun sign(data: ByteArray): ByteArray =
    Signature
      .getInstance("SHA256withECDSA")
      .apply {
        initSign(checkNotNull(keyPair).private)
        update(data)
      }.sign()

  override fun generateHmacKey() {
    hmacKey = ByteArray(32) { (it + generatedHmacKeys).toByte() }
    generatedHmacKeys++
  }

  private var generatedHmacKeys = 0

  override fun hmac(data: ByteArray): ByteArray =
    Mac
      .getInstance("HmacSHA256")
      .apply { init(SecretKeySpec(checkNotNull(hmacKey), "HmacSHA256")) }
      .doFinal(data)

  override fun deleteKeys() {
    keyPair = null
    hmacKey = null
    deleted++
  }
}
