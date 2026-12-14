package com.zephyr.boreal.ui.screens

import com.zephyr.boreal.R
import com.zephyr.boreal.data.repository.SessionRepository
import com.zephyr.boreal.data.repository.StepUpResult
import com.zephyr.boreal.data.repository.UnlockResult
import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.domain.model.StepUpPurpose
import com.zephyr.boreal.store.user.UserSessionStore
import com.zephyr.boreal.ui.components.PatternLockLogic
import com.zephyr.boreal.ui.components.PinEntryLogic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StepUpUiState(
  val kind: SecretKind,
  val pin: String = "",
  val pattern: List<Int> = emptyList(),
  val isBusy: Boolean = false,
  val message: ActivationMessage? = null,
  /** Seconds before the server accepts the next entry. */
  val waitSeconds: Int = 0,
) {
  val canEnter: Boolean
    get() = !isBusy && waitSeconds == 0

  val canSubmit: Boolean
    get() = canEnter && completeEntry() != null

  fun completeEntry(): String? =
    when {
      kind == SecretKind.PIN && PinEntryLogic.isLongEnough(pin) -> pin
      kind == SecretKind.PATTERN && PatternLockLogic.isLongEnough(pattern) -> PatternLockLogic.serialize(pattern)
      else -> null
    }
}

/**
 * Asking for the PIN or pattern again before a sensitive operation, which then runs with the
 * server's one-time grant. The grant is only ever handed to that operation, never kept.
 */
class StepUpPrompt
  @Inject
  constructor(
    private val session: SessionRepository,
    private val sessionStore: UserSessionStore,
  ) {
    private val _state = MutableStateFlow<StepUpUiState?>(null)

    /** Null while the dialog is closed. */
    val state: StateFlow<StepUpUiState?> = _state.asStateFlow()

    fun open(scope: CoroutineScope) {
      scope.launch {
        val kind = sessionStore.currentState().device.secretKind ?: SecretKind.PIN
        _state.value = StepUpUiState(kind)
      }
    }

    fun onDigit(digit: Char) = enter { it.copy(pin = PinEntryLogic.append(it.pin, digit)) }

    fun onBackspace() = enter { it.copy(pin = PinEntryLogic.backspace(it.pin)) }

    fun onPatternChange(pattern: List<Int>) = enter { it.copy(pattern = pattern.distinct()) }

    /** A running operation is not abandoned halfway. */
    fun dismiss() {
      _state.update { if (it?.isBusy == true) it else null }
    }

    /**
     * Checks the entry and, if the server accepts it, runs [operation]; the dialog stays busy until
     * that is done.
     */
    fun submit(
      scope: CoroutineScope,
      purpose: StepUpPurpose,
      operation: suspend (grant: String) -> Unit,
    ) {
      val current = _state.value?.takeIf { it.canEnter } ?: return
      val secret = current.completeEntry()
      if (secret == null) {
        clearShortPattern(current)
        return
      }

      _state.value = current.copy(isBusy = true, message = null)
      scope.launch {
        when (val result = session.stepUp(secret, purpose)) {
          is StepUpResult.Granted -> {
            operation(result.grant)
            _state.value = null
          }
          is StepUpResult.Refused -> onRefused(current.kind, result.reason)
        }
      }
    }

    private fun enter(change: (StepUpUiState) -> StepUpUiState) {
      _state.update { if (it?.canEnter == true) change(it).copy(message = null) else it }
    }

    /** A drawn pattern is submitted as the finger is lifted, so a short one is cleared for the next try. */
    private fun clearShortPattern(current: StepUpUiState) {
      if (current.pattern.isEmpty()) return
      _state.value =
        current.copy(
          pattern = emptyList(),
          message = ActivationMessage(R.string.secret_setup_pattern_too_short),
        )
    }

    private suspend fun onRefused(
      kind: SecretKind,
      reason: UnlockResult,
    ) {
      when (reason) {
        is UnlockResult.WrongSecret ->
          showAgain(kind, wrongEntry(kind, reason.attemptsLeft), reason.retryAfterSeconds ?: 0)
        is UnlockResult.Wait -> showAgain(kind, message = null, waitSeconds = reason.seconds)
        UnlockResult.Offline -> showAgain(kind, ActivationMessage(R.string.activation_error_offline))
        UnlockResult.Failed, UnlockResult.Success -> showAgain(kind, ActivationMessage(R.string.step_up_failed))
        // The lock screen or the activation takes over.
        UnlockResult.DeviceLocked, UnlockResult.Deactivated -> _state.value = null
      }
    }

    private suspend fun showAgain(
      kind: SecretKind,
      message: ActivationMessage?,
      waitSeconds: Int = 0,
    ) {
      _state.value = StepUpUiState(kind, message = message, waitSeconds = waitSeconds)

      var remaining = waitSeconds
      while (remaining > 0) {
        delay(TICK_MILLIS)
        remaining--
        // Cancelling closes the dialog, and the countdown with it.
        _state.update { it?.copy(waitSeconds = remaining) }
        if (_state.value == null) return
      }
    }

    private fun wrongEntry(
      kind: SecretKind,
      attemptsLeft: Int?,
    ): ActivationMessage {
      val isPin = kind == SecretKind.PIN
      return if (attemptsLeft == null) {
        ActivationMessage(if (isPin) R.string.unlock_wrong_pin_online else R.string.unlock_wrong_pattern_online)
      } else {
        ActivationMessage(if (isPin) R.string.unlock_wrong_pin else R.string.unlock_wrong_pattern, attemptsLeft)
      }
    }

    private companion object {
      const val TICK_MILLIS = 1000L
    }
  }
