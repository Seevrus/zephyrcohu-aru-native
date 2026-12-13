package com.zephyr.boreal.store.user

import com.zephyr.boreal.domain.model.SecretKind

enum class ActivationState {
  NONE,
  REQUESTED,
  ACTIVATED,
}

/** Why the phone lost its activation, to be told on the activation screen. */
enum class DeactivationNotice {
  /** An administrator disabled the phone. */
  REVOKED,

  /** The server does not accept the phone's key any more. */
  KEY_MISMATCH,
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
  val failedLocalAttempts: Int = 0,
  /** No entry is accepted before this, after several wrong ones. */
  val nextAttemptAt: String? = null,
  /** The phone may not check an entry itself until the server has accepted one. */
  val requiresOnlineUnlock: Boolean = false,
  /** An administrator has to unlock the phone. */
  val isDeviceLocked: Boolean = false,
  /** When the phone was unlocked without the server, still to be reported. Oldest first. */
  val pendingOfflineUnlocks: List<String> = emptyList(),
  val notice: DeactivationNotice? = null,
) {
  val hasSecret: Boolean
    get() = secretKind != null && localVerifier != null && verifierSalt != null
}
