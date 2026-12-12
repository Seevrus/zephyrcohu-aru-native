package com.zephyr.boreal.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keys in the Android Keystore: non-exportable, in StrongBox when the phone has one and in the
 * TEE otherwise. They are lost on uninstall or a factory reset, which means activating again.
 */
@Singleton
class AndroidKeystoreDeviceKeyManager
  @Inject
  constructor() : DeviceKeyManager {
    private val keyStore: KeyStore by lazy {
      KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    }

    override fun generateKeyPair() {
      keyStore.deleteEntry(SIGNING_ALIAS)
      try {
        generateSigningKey(strongBox = true)
      } catch (
        @Suppress("SwallowedException") e: StrongBoxUnavailableException,
      ) {
        generateSigningKey(strongBox = false)
      }
    }

    private fun generateSigningKey(strongBox: Boolean) {
      val spec =
        KeyGenParameterSpec
          .Builder(SIGNING_ALIAS, KeyProperties.PURPOSE_SIGN)
          .setAlgorithmParameterSpec(ECGenParameterSpec(CURVE))
          .setDigests(KeyProperties.DIGEST_SHA256)
          .setIsStrongBoxBacked(strongBox)
          .build()
      KeyPairGenerator
        .getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE)
        .apply { initialize(spec) }
        .generateKeyPair()
    }

    private fun publicKeyDer(): ByteArray =
      checkNotNull(keyStore.getCertificate(SIGNING_ALIAS)) { "No device key" }.publicKey.encoded

    override fun publicKeyPem(): String = KeyEncoding.publicKeyPem(publicKeyDer())

    override fun fingerprint(): String = KeyEncoding.fingerprint(publicKeyDer())

    override fun sign(data: ByteArray): ByteArray {
      val privateKey = keyStore.getKey(SIGNING_ALIAS, null) as PrivateKey
      return Signature
        .getInstance(SIGNATURE_ALGORITHM)
        .apply {
          initSign(privateKey)
          update(data)
        }.sign()
    }

    override fun generateHmacKey() {
      keyStore.deleteEntry(HMAC_ALIAS)
      val spec = KeyGenParameterSpec.Builder(HMAC_ALIAS, KeyProperties.PURPOSE_SIGN).build()
      KeyGenerator
        .getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, ANDROID_KEYSTORE)
        .apply { init(spec) }
        .generateKey()
    }

    override fun hmac(data: ByteArray): ByteArray {
      val key = keyStore.getKey(HMAC_ALIAS, null) as SecretKey
      return Mac
        .getInstance(HMAC_ALGORITHM)
        .apply { init(key) }
        .doFinal(data)
    }

    override fun deleteKeys() {
      keyStore.deleteEntry(SIGNING_ALIAS)
      keyStore.deleteEntry(HMAC_ALIAS)
    }

    private companion object {
      const val ANDROID_KEYSTORE = "AndroidKeyStore"
      const val SIGNING_ALIAS = "boreal_device_signing_key"
      const val HMAC_ALIAS = "boreal_local_verifier_key"
      const val CURVE = "secp256r1"
      const val SIGNATURE_ALGORITHM = "SHA256withECDSA"
      const val HMAC_ALGORITHM = "HmacSHA256"
    }
  }
