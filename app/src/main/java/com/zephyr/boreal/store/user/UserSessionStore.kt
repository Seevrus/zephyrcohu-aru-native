package com.zephyr.boreal.store.user

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.store.core.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserSessionStore
  @Inject
  constructor(
    private val dataStore: DataStore<Preferences>,
    @param:ApplicationScope private val scope: CoroutineScope,
  ) {
    companion object {
      val TOKEN = stringPreferencesKey("token")
      val EXPIRES_AT = stringPreferencesKey("expires_at")

      val ACTIVATION_STATE = stringPreferencesKey("activation_state")
      val ACTIVATION_REQUEST_ID = intPreferencesKey("activation_request_id")
      val DEVICE_FINGERPRINT = stringPreferencesKey("device_fingerprint")
      val ACTIVATION_USER_CODE = stringPreferencesKey("activation_user_code")
      val SECRET_KIND = stringPreferencesKey("secret_kind")
      val LOCAL_VERIFIER = stringPreferencesKey("local_verifier")
      val VERIFIER_SALT = stringPreferencesKey("verifier_salt")
      val LAST_SERVER_CONFIRMED_AT = stringPreferencesKey("last_server_confirmed_at")
      val FAILED_LOCAL_ATTEMPTS = intPreferencesKey("failed_local_attempts")
      val NEXT_ATTEMPT_AT = stringPreferencesKey("next_attempt_at")
      val REQUIRES_ONLINE_UNLOCK = booleanPreferencesKey("requires_online_unlock")
      val IS_DEVICE_LOCKED = booleanPreferencesKey("is_device_locked")
      val PENDING_OFFLINE_UNLOCKS = stringSetPreferencesKey("pending_offline_unlocks")
      val DEACTIVATION_NOTICE = stringPreferencesKey("deactivation_notice")

      /**
       * A **record** per the persistence-durability convention (see
       * `rn-migration-tasks/00-overview.md`): nothing server-side recreates "we printed the
       * end-errand summary but the app died before the exit/logout sequence finished", so this
       * flag must survive process death for [MainViewModel][com.zephyr.boreal.ui.screens.MainViewModel]'s
       * startup crash-recovery consumer to find it.
       */
      val IS_PENDING_RESET_AFTER_PRINT = booleanPreferencesKey("is_pending_reset_after_print")
    }

    val userState: StateFlow<UserState> =
      dataStore.data
        .map { it.toUserState() }
        .stateIn(
          scope = scope,
          started = SharingStarted.Eagerly,
          initialValue = UserState(),
        )

    /** The activation record as stored, from its first real value on. */
    val deviceRecords: Flow<DeviceRecord> = dataStore.data.map { it.toUserState().device }

    /**
     * What is really stored. [userState] starts empty until DataStore has loaded, which is wrong
     * for a decision made at start-up.
     */
    suspend fun currentState(): UserState = dataStore.data.first().toUserState()

    private fun Preferences.toUserState(): UserState =
      UserState(
        storedToken = this[TOKEN]?.let { StoredToken(token = it, expiresAt = this[EXPIRES_AT]) },
        device =
          DeviceRecord(
            activationState =
              this[ACTIVATION_STATE]?.let { runCatching { ActivationState.valueOf(it) }.getOrNull() }
                ?: ActivationState.NONE,
            requestId = this[ACTIVATION_REQUEST_ID],
            fingerprint = this[DEVICE_FINGERPRINT],
            userCode = this[ACTIVATION_USER_CODE],
            secretKind = SecretKind.fromWireName(this[SECRET_KIND]),
            localVerifier = this[LOCAL_VERIFIER],
            verifierSalt = this[VERIFIER_SALT],
            lastServerConfirmedAt = this[LAST_SERVER_CONFIRMED_AT],
            failedLocalAttempts = this[FAILED_LOCAL_ATTEMPTS] ?: 0,
            nextAttemptAt = this[NEXT_ATTEMPT_AT],
            requiresOnlineUnlock = this[REQUIRES_ONLINE_UNLOCK] == true,
            isDeviceLocked = this[IS_DEVICE_LOCKED] == true,
            pendingOfflineUnlocks = this[PENDING_OFFLINE_UNLOCKS].orEmpty().sorted(),
            notice =
              this[DEACTIVATION_NOTICE]?.let { runCatching { DeactivationNotice.valueOf(it) }.getOrNull() },
          ),
      )

    /** The phone asked to be activated; the approver has yet to decide. */
    suspend fun recordActivationRequest(
      requestId: Int,
      fingerprint: String,
      userCode: String,
    ) {
      dataStore.edit { preferences ->
        preferences[ACTIVATION_STATE] = ActivationState.REQUESTED.name
        preferences[ACTIVATION_REQUEST_ID] = requestId
        preferences[DEVICE_FINGERPRINT] = fingerprint
        preferences[ACTIVATION_USER_CODE] = userCode
        preferences.remove(DEACTIVATION_NOTICE)
      }
    }

    /** The code was accepted: the phone has a session, and the server has just confirmed it. */
    suspend fun recordActivated(
      token: StoredToken,
      confirmedAt: String,
    ) {
      dataStore.edit { preferences ->
        preferences[ACTIVATION_STATE] = ActivationState.ACTIVATED.name
        preferences.remove(ACTIVATION_REQUEST_ID)
        preferences[LAST_SERVER_CONFIRMED_AT] = confirmedAt
        preferences.putToken(token)
      }
    }

    suspend fun recordSecret(
      kind: SecretKind,
      verifier: String,
      salt: String,
    ) {
      dataStore.edit { preferences ->
        preferences[SECRET_KIND] = kind.wireName
        preferences[LOCAL_VERIFIER] = verifier
        preferences[VERIFIER_SALT] = salt
        preferences.clearAttempts()
        preferences.remove(REQUIRES_ONLINE_UNLOCK)
      }
    }

    /** The server issued a session, so it considers this phone in good standing. */
    suspend fun recordSessionConfirmed(
      token: StoredToken,
      confirmedAt: String,
    ) {
      dataStore.edit { preferences ->
        preferences.putToken(token)
        preferences[LAST_SERVER_CONFIRMED_AT] = confirmedAt
        preferences.remove(IS_DEVICE_LOCKED)
      }
    }

    suspend fun recordFailedAttempt(
      failedAttempts: Int,
      nextAttemptAt: String?,
    ) {
      dataStore.edit { preferences ->
        preferences[FAILED_LOCAL_ATTEMPTS] = failedAttempts
        nextAttemptAt?.let { preferences[NEXT_ATTEMPT_AT] = it } ?: preferences.remove(NEXT_ATTEMPT_AT)
      }
    }

    suspend fun clearFailedAttempts() {
      dataStore.edit { it.clearAttempts() }
    }

    /** The server has not let the last entry through: it has to accept one before the phone may. */
    suspend fun requireOnlineUnlock() {
      dataStore.edit { it[REQUIRES_ONLINE_UNLOCK] = true }
    }

    /** An administrator locked the phone: its session is over. */
    suspend fun recordDeviceLocked() {
      dataStore.edit { preferences ->
        preferences.putToken(null)
        preferences[IS_DEVICE_LOCKED] = true
        preferences[REQUIRES_ONLINE_UNLOCK] = true
      }
    }

    /** Lets the user try the server again, which says whether the phone is still locked. */
    suspend fun clearDeviceLocked() {
      dataStore.edit { it.remove(IS_DEVICE_LOCKED) }
    }

    suspend fun addOfflineUnlock(occurredAt: String) {
      dataStore.edit { preferences ->
        preferences[PENDING_OFFLINE_UNLOCKS] = preferences[PENDING_OFFLINE_UNLOCKS].orEmpty() + occurredAt
      }
    }

    suspend fun removeOfflineUnlocks(occurredAt: Collection<String>) {
      dataStore.edit { preferences ->
        preferences[PENDING_OFFLINE_UNLOCKS] = preferences[PENDING_OFFLINE_UNLOCKS].orEmpty() - occurredAt.toSet()
      }
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.clearAttempts() {
      remove(FAILED_LOCAL_ATTEMPTS)
      remove(NEXT_ATTEMPT_AT)
    }

    /** Forgets that this phone was ever activated. Only the last user code stays, to pre-fill the next request. */
    suspend fun deactivate(notice: DeactivationNotice? = null) {
      dataStore.edit { preferences ->
        preferences.putToken(null)
        preferences.remove(IS_PENDING_RESET_AFTER_PRINT)
        preferences.remove(ACTIVATION_STATE)
        preferences.remove(ACTIVATION_REQUEST_ID)
        preferences.remove(DEVICE_FINGERPRINT)
        preferences.remove(SECRET_KIND)
        preferences.remove(LOCAL_VERIFIER)
        preferences.remove(VERIFIER_SALT)
        preferences.remove(LAST_SERVER_CONFIRMED_AT)
        preferences.clearAttempts()
        preferences.remove(REQUIRES_ONLINE_UNLOCK)
        preferences.remove(IS_DEVICE_LOCKED)
        preferences.remove(PENDING_OFFLINE_UNLOCKS)
        notice?.let { preferences[DEACTIVATION_NOTICE] = it.name }
      }
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.putToken(token: StoredToken?) {
      if (token != null) {
        this[TOKEN] = token.token
        token.expiresAt?.let { this[EXPIRES_AT] = it } ?: remove(EXPIRES_AT)
      } else {
        remove(TOKEN)
        remove(EXPIRES_AT)
      }
    }

    val isPendingResetAfterPrint: Flow<Boolean> =
      dataStore.data.map { preferences -> preferences[IS_PENDING_RESET_AFTER_PRINT] == true }

    suspend fun setPendingResetAfterPrint(isPending: Boolean) {
      dataStore.edit { preferences ->
        if (isPending) {
          preferences[IS_PENDING_RESET_AFTER_PRINT] = true
        } else {
          preferences.remove(IS_PENDING_RESET_AFTER_PRINT)
        }
      }
    }
  }
