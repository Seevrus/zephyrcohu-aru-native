package com.zephyr.boreal.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zephyr.boreal.R
import com.zephyr.boreal.data.repository.ActivationFailure
import com.zephyr.boreal.data.repository.ActivationResult
import com.zephyr.boreal.data.repository.DeviceActivationRepository
import com.zephyr.boreal.store.user.ActivationState
import com.zephyr.boreal.store.user.DeactivationNotice
import com.zephyr.boreal.store.user.UserSessionStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ActivationStep {
  /** The record has not been read yet. */
  LOADING,

  /** Asking who the user is. */
  USER_CODE,

  /** Asked; waiting for the approver, and for the code. */
  WAITING,
}

data class ActivationUiState(
  val step: ActivationStep = ActivationStep.LOADING,
  val userName: String = "",
  val companyCode: String = DEFAULT_COMPANY_CODE,
  val code: String = "",
  val fingerprint: String? = null,
  val isBusy: Boolean = false,
  val message: ActivationMessage? = null,
) {
  /** What the approver looks for: `user@company`, as the old login put it together. */
  val userCode: String
    get() = if (userName.isBlank()) "" else "${userName.trim()}@$companyCode"
}

private const val DEFAULT_COMPANY_CODE = "002"

sealed interface ActivationEvent {
  /** The phone is activated: on to choosing the PIN or pattern. */
  data object Activated : ActivationEvent
}

/**
 * The activation steps, resumable at any point: the position is read from the record that the
 * repository keeps, so a closed app (or a dead process) comes back to the same step.
 */
@HiltViewModel
class ActivationViewModel
  @Inject
  constructor(
    private val repository: DeviceActivationRepository,
    private val sessionStore: UserSessionStore,
  ) : ViewModel() {
    private val _uiState = MutableStateFlow(ActivationUiState())
    val uiState: StateFlow<ActivationUiState> = _uiState.asStateFlow()

    private val eventChannel = Channel<ActivationEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    init {
      viewModelScope.launch {
        val device = sessionStore.currentState().device
        val userName = device.userCode.orEmpty().substringBefore('@')
        val companyCode = device.userCode?.substringAfter('@', "")?.ifBlank { null } ?: DEFAULT_COMPANY_CODE
        when (device.activationState) {
          ActivationState.NONE ->
            _uiState.update {
              it.copy(
                step = ActivationStep.USER_CODE,
                userName = userName,
                companyCode = companyCode,
                message = device.notice?.toMessage(),
              )
            }
          ActivationState.REQUESTED ->
            _uiState.update {
              it.copy(
                step = ActivationStep.WAITING,
                userName = userName,
                companyCode = companyCode,
                fingerprint = device.fingerprint,
              )
            }
          ActivationState.ACTIVATED -> eventChannel.send(ActivationEvent.Activated)
        }
      }
    }

    private fun DeactivationNotice.toMessage(): ActivationMessage =
      when (this) {
        DeactivationNotice.REVOKED -> ActivationMessage(R.string.activation_notice_revoked)
        DeactivationNotice.KEY_MISMATCH -> ActivationMessage(R.string.activation_notice_key_mismatch)
      }

    fun onUserNameChange(userName: String) {
      _uiState.update { it.copy(userName = userName.filterNot(Char::isWhitespace), message = null) }
    }

    fun onCompanyCodeChange(companyCode: String) {
      _uiState.update { it.copy(companyCode = companyCode, message = null) }
    }

    fun onCodeChange(code: String) {
      _uiState.update { it.copy(code = code.filter(Char::isDigit).take(CODE_LENGTH), message = null) }
    }

    fun submitUserCode() {
      val userCode = _uiState.value.userCode
      if (!USER_CODE_FORMAT.matches(userCode)) {
        _uiState.update { it.copy(message = ActivationMessage(R.string.activation_error_user_code_format)) }
        return
      }

      viewModelScope.launch {
        _uiState.update { it.copy(isBusy = true, message = null) }
        when (val result = repository.requestActivation(userCode)) {
          is ActivationResult.Success ->
            _uiState.update {
              it.copy(
                isBusy = false,
                step = ActivationStep.WAITING,
                fingerprint = result.data,
                code = "",
              )
            }
          is ActivationResult.Failure ->
            _uiState.update { it.copy(isBusy = false, message = result.toMessage()) }
        }
      }
    }

    fun submitCode() {
      val code = _uiState.value.code
      if (code.length != CODE_LENGTH) return

      viewModelScope.launch {
        _uiState.update { it.copy(isBusy = true, message = null) }
        when (val result = repository.activate(code)) {
          // Stays busy: the screen is left next, and showing the form again in between flickers.
          is ActivationResult.Success -> eventChannel.send(ActivationEvent.Activated)
          is ActivationResult.Failure -> onActivationRefused(result)
        }
      }
    }

    private suspend fun onActivationRefused(result: ActivationResult.Failure) {
      when (result.kind) {
        // The request is over, whatever the user does next: only a new one helps.
        ActivationFailure.ATTEMPTS_EXHAUSTED,
        ActivationFailure.REQUEST_DEAD,
        -> {
          repository.startOver()
          _uiState.update {
            it.copy(
              isBusy = false,
              step = ActivationStep.USER_CODE,
              fingerprint = null,
              code = "",
              message = result.toMessage(),
            )
          }
        }
        ActivationFailure.INVALID_CODE ->
          _uiState.update { it.copy(isBusy = false, code = "", message = result.toMessage()) }
        else -> _uiState.update { it.copy(isBusy = false, message = result.toMessage()) }
      }
    }

    /** Gives up the pending request (it is superseded when the next one is made) and asks again. */
    fun newRequest() {
      viewModelScope.launch {
        repository.startOver()
        _uiState.update {
          it.copy(step = ActivationStep.USER_CODE, fingerprint = null, code = "", message = null)
        }
      }
    }

    companion object {
      private const val CODE_LENGTH = 8
      private val USER_CODE_FORMAT = Regex("""^[^@\s]+@[^@\s]+$""")
    }
  }
