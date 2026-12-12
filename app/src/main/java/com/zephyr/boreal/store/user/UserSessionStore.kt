package com.zephyr.boreal.store.user

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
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
      val IS_PASSWORD_EXPIRED = booleanPreferencesKey("is_password_expired")
      val EXPIRES_AT = stringPreferencesKey("expires_at")

      val ACTIVATION_STATE = stringPreferencesKey("activation_state")
      val ACTIVATION_REQUEST_ID = intPreferencesKey("activation_request_id")
      val DEVICE_FINGERPRINT = stringPreferencesKey("device_fingerprint")
      val ACTIVATION_USER_CODE = stringPreferencesKey("activation_user_code")
      val SECRET_KIND = stringPreferencesKey("secret_kind")
      val LOCAL_VERIFIER = stringPreferencesKey("local_verifier")
      val VERIFIER_SALT = stringPreferencesKey("verifier_salt")
      val LAST_SERVER_CONFIRMED_AT = stringPreferencesKey("last_server_confirmed_at")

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

    /**
     * What is really stored. [userState] starts empty until DataStore has loaded, which is wrong
     * for a decision made at start-up.
     */
    suspend fun currentState(): UserState = dataStore.data.first().toUserState()

    private fun Preferences.toUserState(): UserState {
      val token = this[TOKEN]
      val isPasswordExpired = this[IS_PASSWORD_EXPIRED]

      return UserState(
        storedToken =
          if (token != null && isPasswordExpired != null) {
            StoredToken(token = token, isPasswordExpired = isPasswordExpired, expiresAt = this[EXPIRES_AT])
          } else {
            null
          },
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
          ),
      )
    }

    suspend fun updateSession(token: StoredToken?) {
      dataStore.edit { preferences ->
        preferences.putToken(token)
      }
    }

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
      }
    }

    /** Ends the session. The phone stays activated, with its secret. */
    suspend fun clearSession() {
      dataStore.edit { preferences ->
        preferences.putToken(null)
        preferences.remove(IS_PENDING_RESET_AFTER_PRINT)
      }
    }

    /** Forgets that this phone was ever activated. Only the last user code stays, to pre-fill the next request. */
    suspend fun deactivate() {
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
      }
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.putToken(token: StoredToken?) {
      if (token != null) {
        this[TOKEN] = token.token
        this[IS_PASSWORD_EXPIRED] = token.isPasswordExpired
        token.expiresAt?.let { this[EXPIRES_AT] = it } ?: remove(EXPIRES_AT)
      } else {
        remove(TOKEN)
        remove(IS_PASSWORD_EXPIRED)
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
