package com.zephyr.boreal.ui.screens

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zephyr.boreal.R
import com.zephyr.boreal.data.repository.ActivationFailure
import com.zephyr.boreal.data.repository.ActivationResult
import com.zephyr.boreal.data.repository.DeviceActivationRepository
import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.store.user.UserSessionStore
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
  /** Changing only: the current secret. */
  OLD,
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
  /** An existing secret is being changed. */
  val isChange: Boolean = false,
)

sealed interface SecretSetupEvent {
  data object Done : SecretSetupEvent

  data object RestartActivation : SecretSetupEvent
}

/**
 * Choosing a PIN or pattern: choose the kind, enter it, enter it again, and save it. A change asks
 * for the current one first. Secrets live in memory only until they are saved.
 */
@HiltViewModel
class SecretSetupViewModel
  @Inject
  constructor(
    private val repository: DeviceActivationRepository,
    sessionStore: UserSessionStore,
    savedStateHandle: SavedStateHandle,
  ) : ViewModel() {
    private val isChange = savedStateHandle.get<Boolean>(CHANGE_ARGUMENT) == true
    private val _uiState =
      MutableStateFlow(
        SecretSetupUiState(step = if (isChange) SecretSetupStep.OLD else SecretSetupStep.CHOOSE, isChange = isChange),
      )
    val uiState: StateFlow<SecretSetupUiState> = _uiState.asStateFlow()

    private val eventChannel = Channel<SecretSetupEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    private var firstEntry: String? = null
    private var oldKind: SecretKind? = null
    private var oldSecret: String? = null

    init {
      if (isChange) {
        viewModelScope.launch {
          oldKind = sessionStore.currentState().device.secretKind
          _uiState.update { it.copy(kind = oldKind) }
        }
      }
    }

    fun chooseKind(kind: SecretKind) {
      _uiState.update { SecretSetupUiState(step = SecretSetupStep.ENTER, kind = kind, isChange = isChange) }
    }

    /** Back to choosing between PIN and pattern, forgetting what was entered. */
    fun backToChoice() {
      val step = _uiState.value.step
      if (_uiState.value.isBusy || step == SecretSetupStep.CHOOSE || step == SecretSetupStep.OLD) return
      firstEntry = null
      _uiState.update { SecretSetupUiState(isChange = isChange) }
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
          SecretSetupStep.OLD -> {
            oldSecret = entered
            _uiState.update {
              it.copy(step = SecretSetupStep.CHOOSE, kind = null, pin = "", pattern = emptyList(), message = null)
            }
          }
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
        when (val result = repository.setSecret(kind, entered, oldSecret)) {
          // Stays busy: the screen is left next, and showing the entry again in between flickers.
          is ActivationResult.Success -> eventChannel.send(SecretSetupEvent.Done)
          is ActivationResult.Failure -> onRefused(result)
        }
      }
    }

    private fun onRefused(result: ActivationResult.Failure) {
      val isOldRefused =
        result.kind == ActivationFailure.WRONG_OLD_SECRET || result.kind == ActivationFailure.RETRY_LATER
      if (isOldRefused) {
        firstEntry = null
        oldSecret = null
      }
      _uiState.update {
        it.copy(
          step = if (isOldRefused) SecretSetupStep.OLD else it.step,
          kind = if (isOldRefused) oldKind else it.kind,
          // Anything else keeps the confirmation, so that saving can be tried again.
          pin = if (isOldRefused) "" else it.pin,
          pattern = if (isOldRefused) emptyList() else it.pattern,
          isBusy = false,
          message = result.toMessage(),
          needsReactivation = result.kind == ActivationFailure.SECRET_ALREADY_SET,
        )
      }
    }

    fun restartActivation() {
      viewModelScope.launch {
        repository.startOver()
        eventChannel.send(SecretSetupEvent.RestartActivation)
      }
    }

    companion object {
      const val CHANGE_ARGUMENT = "change"
    }
  }
