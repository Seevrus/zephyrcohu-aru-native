package com.zephyr.boreal.ui.screens

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.zephyr.boreal.R
import com.zephyr.boreal.data.repository.ActivationFailure
import com.zephyr.boreal.data.repository.ActivationResult

/** A line to show the user: a string resource and, when it has one, the number to put in it. */
data class ActivationMessage(
  @param:StringRes val resId: Int,
  val argument: Int? = null,
)

/** What each way the server can refuse means to the person holding the phone. */
internal fun ActivationResult.Failure.toMessage(): ActivationMessage =
  when (kind) {
    ActivationFailure.INVALID_INPUT -> ActivationMessage(R.string.activation_error_invalid_input)
    ActivationFailure.THROTTLED -> ActivationMessage(R.string.activation_error_throttled)
    ActivationFailure.OFFLINE -> ActivationMessage(R.string.activation_error_offline)
    ActivationFailure.REQUEST_DEAD -> ActivationMessage(R.string.activation_error_request_dead)
    ActivationFailure.NOT_APPROVED -> ActivationMessage(R.string.activation_error_not_approved)
    ActivationFailure.INVALID_CODE -> ActivationMessage(R.string.activation_error_invalid_code, attemptsLeft)
    ActivationFailure.ATTEMPTS_EXHAUSTED -> ActivationMessage(R.string.activation_error_attempts_exhausted)
    ActivationFailure.SECRET_ALREADY_SET -> ActivationMessage(R.string.secret_setup_already_set)
    ActivationFailure.FINGERPRINT_MISMATCH -> ActivationMessage(R.string.activation_error_fingerprint)
    ActivationFailure.WRONG_OLD_SECRET -> ActivationMessage(R.string.change_secret_wrong_old, attemptsLeft)
    ActivationFailure.RETRY_LATER -> ActivationMessage(R.string.change_secret_retry_later, retryAfterSeconds)
    ActivationFailure.DEVICE_LOCKED -> ActivationMessage(R.string.device_locked_message)
    ActivationFailure.UNKNOWN -> ActivationMessage(R.string.activation_error_unknown)
  }

@Composable
internal fun ActivationMessage.asString(): String =
  if (argument == null) stringResource(resId) else stringResource(resId, argument)
