package com.zephyr.boreal.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zephyr.boreal.R
import com.zephyr.boreal.data.repository.DeviceActivationRepository
import com.zephyr.boreal.data.repository.SessionRepository
import com.zephyr.boreal.data.repository.UnlockResult
import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.security.AppLock
import com.zephyr.boreal.security.LocalVerifier
import com.zephyr.boreal.security.TimeSource
import com.zephyr.boreal.security.UnlockPolicy
import com.zephyr.boreal.store.core.ApplicationScope
import com.zephyr.boreal.store.user.DeviceRecord
import com.zephyr.boreal.store.user.UserSessionStore
import com.zephyr.boreal.ui.components.PatternLockLogic
import com.zephyr.boreal.ui.components.PinEntryLogic
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class UnlockUiState(
  val userName: String = "",
  val kind: SecretKind? = null,
  val pin: String = "",
  val pattern: List<Int> = emptyList(),
  val isBusy: Boolean = false,
  val message: ActivationMessage? = null,
  /** Seconds before the next entry is accepted, after several wrong ones. */
  val waitSeconds: Int = 0,
  val isOnline: Boolean = true,
  /** Only the server may check the entry, and there is no way to reach it. */
  val needsInternet: Boolean = false,
  val isDeviceLocked: Boolean = false,
  val showsForgotDialog: Boolean = false,
) {
  val canEnter: Boolean
    get() = !isBusy && waitSeconds == 0
}

/**
 * Letting the user back in. The phone checks the entry itself and opens at once, with the server
 * told afterwards; only when it may not (see [UnlockPolicy]) is the server asked first.
 */
@HiltViewModel
@Suppress("LongParameterList", "TooManyFunctions")
class UnlockViewModel
  @Inject
  constructor(
    private val sessionStore: UserSessionStore,
    private val verifier: LocalVerifier,
    private val session: SessionRepository,
    private val activation: DeviceActivationRepository,
    private val appLock: AppLock,
    private val time: TimeSource,
    private val connectivityObserver: ConnectivityObserver,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
  ) : ViewModel() {
    private val _uiState = MutableStateFlow(UnlockUiState())
    val uiState: StateFlow<UnlockUiState> = _uiState.asStateFlow()

    private var countdown: Job? = null

    init {
      viewModelScope.launch {
        combine(sessionStore.deviceRecords, connectivityObserver.isInternetReachable, ::Pair)
          .collect { (record, isOnline) ->
            _uiState.update {
              it.copy(
                // The company code is only ever shown where the company is chosen, during activation.
                userName = record.userCode.orEmpty().substringBefore('@'),
                kind = record.secretKind,
                isOnline = isOnline,
                needsInternet = !isOnline && !UnlockPolicy.canCheckLocally(record, time.now()),
                isDeviceLocked = record.isDeviceLocked,
              )
            }
            startCountdown(record)
          }
      }
    }

    fun onDigit(digit: Char) {
      if (!_uiState.value.canEnter) return
      _uiState.update { it.copy(pin = PinEntryLogic.append(it.pin, digit), message = null) }
    }

    fun onBackspace() {
      if (!_uiState.value.canEnter) return
      _uiState.update { it.copy(pin = PinEntryLogic.backspace(it.pin), message = null) }
    }

    fun onPatternChange(pattern: List<Int>) {
      if (!_uiState.value.canEnter) return
      _uiState.update { it.copy(pattern = pattern.distinct(), message = null) }
    }

    /** The finger was lifted: a drawn pattern is its own confirmation. */
    fun onPatternFinished() {
      val state = _uiState.value
      val isTooShort = state.pattern.isNotEmpty() && !PatternLockLogic.isLongEnough(state.pattern)
      if (state.canEnter && isTooShort) {
        // Too short to be anyone's pattern: cleared for the next try, and not counted as one.
        _uiState.update {
          it.copy(pattern = emptyList(), message = ActivationMessage(R.string.secret_setup_pattern_too_short))
        }
      } else {
        onSubmit()
      }
    }

    fun onSubmit() {
      val state = _uiState.value
      val secret = state.completeEntry()
      if (!state.canEnter || secret == null) return

      _uiState.update { it.copy(isBusy = true, message = null) }
      viewModelScope.launch {
        val record = sessionStore.currentState().device
        val isOpening =
          if (UnlockPolicy.canCheckLocally(record, time.now())) {
            checkOnPhone(record, secret)
          } else {
            checkOnServer(record, secret)
          }
        // Once accepted, the screen stays busy until it is left, so the keys do not flash up again.
        if (!isOpening) {
          _uiState.update { it.copy(isBusy = false, pin = "", pattern = emptyList()) }
        }
      }
    }

    fun onRetryLockedDevice() {
      viewModelScope.launch { sessionStore.clearDeviceLocked() }
    }

    fun onForgotSecret() {
      _uiState.update { it.copy(showsForgotDialog = true) }
    }

    fun onForgotDismissed() {
      _uiState.update { it.copy(showsForgotDialog = false) }
    }

    /** Not an unlock: the activation is dropped, and the phone has to be approved again. */
    fun onForgotConfirmed() {
      onForgotDismissed()
      viewModelScope.launch { activation.startOver() }
    }

    private fun UnlockUiState.completeEntry(): String? =
      when {
        kind == SecretKind.PIN && PinEntryLogic.isLongEnough(pin) -> pin
        kind == SecretKind.PATTERN && PatternLockLogic.isLongEnough(pattern) -> PatternLockLogic.serialize(pattern)
        else -> null
      }

    /** Whether the app is opening. */
    private suspend fun checkOnPhone(
      record: DeviceRecord,
      secret: String,
    ): Boolean {
      if (!verifier.matches(secret, record.verifierSalt.orEmpty(), record.localVerifier.orEmpty())) {
        countWrongEntry(record)
        return false
      }

      sessionStore.clearFailedAttempts()
      // The roles on the phone may be out of date, and opening on them would flash the "no access" screen.
      return if (connectivityObserver.isInternetReachable.value && session.isAppRoleMissing()) {
        checkOnServer(record, secret)
      } else {
        openAtOnce(secret)
        true
      }
    }

    private fun openAtOnce(secret: String) {
      val unlockedAt = time.now().toString()
      appLock.unlock()
      // Outlives this screen, which is left now.
      applicationScope.launch {
        session.confirmLocalUnlock(secret, unlockedAt, connectivityObserver.isInternetReachable.value)
      }
    }

    private suspend fun countWrongEntry(record: DeviceRecord) {
      val failures = record.failedLocalAttempts + 1
      recordWait(failures, UnlockPolicy.waitAfter(failures).seconds)
      val attemptsLeft = UnlockPolicy.LOCAL_ATTEMPT_LIMIT - failures
      if (attemptsLeft <= 0) sessionStore.requireOnlineUnlock()
      _uiState.update { it.copy(message = wrongEntry(record.secretKind, attemptsLeft.takeIf { left -> left > 0 })) }
    }

    /** Whether the app is opening. */
    private suspend fun checkOnServer(
      record: DeviceRecord,
      secret: String,
    ): Boolean {
      if (!connectivityObserver.isInternetReachable.value) {
        show(R.string.unlock_needs_internet)
        return false
      }

      when (val result = session.unlockOnServer(secret)) {
        UnlockResult.Success -> {
          val local = verifier.create(secret)
          sessionStore.recordSecret(checkNotNull(record.secretKind), local.value, local.salt)
          appLock.unlock()
        }
        is UnlockResult.WrongSecret -> {
          // The phone's own check may be out of date, so the server has to accept the next entry.
          sessionStore.requireOnlineUnlock()
          recordWait(record.failedLocalAttempts, result.retryAfterSeconds?.toLong() ?: 0)
          _uiState.update { it.copy(message = wrongEntry(record.secretKind, result.attemptsLeft)) }
        }
        is UnlockResult.Wait -> recordWait(record.failedLocalAttempts, result.seconds.toLong())
        UnlockResult.Offline -> show(R.string.unlock_needs_internet)
        UnlockResult.Failed -> show(R.string.unlock_failed)
        // The record says so, and the screen or the app follows it.
        UnlockResult.DeviceLocked, UnlockResult.Deactivated -> Unit
      }
      return !appLock.isLocked.value
    }

    private suspend fun recordWait(
      failures: Int,
      seconds: Long,
    ) {
      val until = if (seconds > 0) time.now().plusSeconds(seconds).toString() else null
      sessionStore.recordFailedAttempt(failures, until)
    }

    private fun wrongEntry(
      kind: SecretKind?,
      attemptsLeft: Int?,
    ): ActivationMessage {
      val isPin = kind == SecretKind.PIN
      return if (attemptsLeft == null) {
        ActivationMessage(if (isPin) R.string.unlock_wrong_pin_online else R.string.unlock_wrong_pattern_online)
      } else {
        ActivationMessage(if (isPin) R.string.unlock_wrong_pin else R.string.unlock_wrong_pattern, attemptsLeft)
      }
    }

    private fun show(messageResId: Int) {
      _uiState.update { it.copy(message = ActivationMessage(messageResId)) }
    }

    private fun startCountdown(record: DeviceRecord) {
      countdown?.cancel()
      countdown =
        viewModelScope.launch {
          var remaining = UnlockPolicy.remainingWaitSeconds(record, time.now())
          _uiState.update { it.copy(waitSeconds = remaining) }
          while (remaining > 0) {
            delay(TICK_MILLIS)
            // The clock catches up after the phone has slept; counting down ends the wait even if it stands.
            remaining = minOf(remaining - 1, UnlockPolicy.remainingWaitSeconds(record, time.now()))
            _uiState.update { it.copy(waitSeconds = remaining) }
          }
        }
    }

    private companion object {
      const val TICK_MILLIS = 1000L
    }
  }
