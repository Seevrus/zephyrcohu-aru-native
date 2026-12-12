package com.zephyr.boreal.store.user

import com.zephyr.boreal.domain.model.SecretKind

enum class ActivationState {
  NONE,
  REQUESTED,
  ACTIVATED,
}

/**
 * Where this phone stands in its activation, and the proof it keeps of the user's secret. A
 * **record**: the server cannot recreate it, so it survives process death and is left out of
 * Auto Backup (a restored record would come back without its keys).
 */
data class DeviceRecord(
  val activationState: ActivationState = ActivationState.NONE,
  val requestId: Int? = null,
  val fingerprint: String? = null,
  val userCode: String? = null,
  val secretKind: SecretKind? = null,
  val localVerifier: String? = null,
  val verifierSalt: String? = null,
  val lastServerConfirmedAt: String? = null,
) {
  val hasSecret: Boolean
    get() = secretKind != null && localVerifier != null && verifierSalt != null
}
