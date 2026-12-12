package com.zephyr.boreal.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zephyr.boreal.R
import com.zephyr.boreal.data.repository.ActivationFailure
import com.zephyr.boreal.data.repository.ActivationResult
import com.zephyr.boreal.data.repository.DeviceActivationRepository
import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.ui.components.PatternLockLogic
import com.zephyr.boreal.ui.components.PinEntryLogic
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SecretSetupStep {
  CHOOSE,
  ENTER,
  CONFIRM,
}

data class SecretSetupUiState(
  val step: SecretSetupStep = SecretSetupStep.CHOOSE,
  val kind: SecretKind? = null,
  val pin: String = "",
  val pattern: List<Int> = emptyList(),
  val isBusy: Boolean = false,
  val message: ActivationMessage? = null,
  /** The server holds a secret this phone cannot check: only a new activation helps. */
  val needsReactivation: Boolean = false,
)

sealed interface SecretSetupEvent {
  data object Done : SecretSetupEvent

  data object RestartActivation : SecretSetupEvent
}

/**
 * Choosing the first PIN or pattern: choose the kind, enter it, enter it again, and save it. The
 * secret lives in memory only until it is saved.
 */
@HiltViewModel
class SecretSetupViewModel
  @Inject
  constructor(
    private val repository: DeviceActivationRepository,
  ) : ViewModel() {
    private val _uiState = MutableStateFlow(SecretSetupUiState())
    val uiState: StateFlow<SecretSetupUiState> = _uiState.asStateFlow()

    private val eventChannel = Channel<SecretSetupEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    private var firstEntry: String? = null

    fun chooseKind(kind: SecretKind) {
      _uiState.update { SecretSetupUiState(step = SecretSetupStep.ENTER, kind = kind) }
    }

    /** Back to choosing between PIN and pattern, forgetting what was entered. */
    fun backToChoice() {
      if (_uiState.value.isBusy || _uiState.value.step == SecretSetupStep.CHOOSE) return
      firstEntry = null
      _uiState.update { SecretSetupUiState() }
    }

    fun onDigit(digit: Char) {
      if (_uiState.value.isBusy) return
      _uiState.update { it.copy(pin = PinEntryLogic.append(it.pin, digit), message = null) }
    }

    fun onBackspace() {
      if (_uiState.value.isBusy) return
      _uiState.update { it.copy(pin = PinEntryLogic.backspace(it.pin), message = null) }
    }

    fun onPatternChange(pattern: List<Int>) {
      if (_uiState.value.isBusy) return
      _uiState.update { it.copy(pattern = pattern.distinct(), message = null) }
    }

    /** The finger was lifted: a drawn pattern is its own confirmation. */
    fun onPatternFinished() = onSubmit()

    fun onClear() {
      if (_uiState.value.isBusy) return
      _uiState.update { it.copy(pin = "", pattern = emptyList(), message = null) }
    }

    fun onSubmit() {
      val state = _uiState.value
      val kind = state.kind
      if (kind == null || state.isBusy) return

      if (!state.isLongEnough(kind)) {
        val tooShort = tooShortMessage(kind)
        _uiState.update { it.copy(pin = "", pattern = emptyList(), message = ActivationMessage(tooShort)) }
      } else {
        val entered = if (kind == SecretKind.PIN) state.pin else PatternLockLogic.serialize(state.pattern)
        when (state.step) {
          SecretSetupStep.ENTER -> {
            firstEntry = entered
            _uiState.update { it.copy(step = SecretSetupStep.CONFIRM, pin = "", pattern = emptyList(), message = null) }
          }
          SecretSetupStep.CONFIRM -> confirm(kind, entered)
          SecretSetupStep.CHOOSE -> Unit
        }
      }
    }

    private fun SecretSetupUiState.isLongEnough(kind: SecretKind): Boolean =
      when (kind) {
        SecretKind.PIN -> PinEntryLogic.isLongEnough(pin)
        SecretKind.PATTERN -> PatternLockLogic.isLongEnough(pattern)
      }

    private fun tooShortMessage(kind: SecretKind): Int =
      when (kind) {
        SecretKind.PIN -> R.string.secret_setup_pin_too_short
        SecretKind.PATTERN -> R.string.secret_setup_pattern_too_short
      }

    private fun confirm(
      kind: SecretKind,
      entered: String,
    ) {
      if (entered != firstEntry) {
        firstEntry = null
        _uiState.update {
          it.copy(
            step = SecretSetupStep.ENTER,
            pin = "",
            pattern = emptyList(),
            message = ActivationMessage(R.string.secret_setup_mismatch),
          )
        }
        return
      }

      viewModelScope.launch {
        _uiState.update { it.copy(isBusy = true, message = null) }
        when (val result = repository.setSecret(kind, entered)) {
          // Stays busy: the screen is left next, and showing the entry again in between flickers.
          is ActivationResult.Success -> eventChannel.send(SecretSetupEvent.Done)
          is ActivationResult.Failure ->
            _uiState.update {
              it.copy(
                isBusy = false,
                message = result.toMessage(),
                needsReactivation = result.kind == ActivationFailure.SECRET_ALREADY_SET,
              )
            }
        }
      }
    }

    fun restartActivation() {
      viewModelScope.launch {
        repository.startOver()
        eventChannel.send(SecretSetupEvent.RestartActivation)
      }
    }
  }
