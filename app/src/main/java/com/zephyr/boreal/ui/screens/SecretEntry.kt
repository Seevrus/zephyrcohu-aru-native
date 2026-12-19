package com.zephyr.boreal.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.zephyr.boreal.R
import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.ui.components.PatternLockLogic
import com.zephyr.boreal.ui.components.PinEntryLogic

private const val SECONDS_PER_MINUTE = 60

/** The PIN or pattern as the server takes it, or null while it is too short to be one. */
internal fun completeSecret(
  kind: SecretKind?,
  pin: String,
  pattern: List<Int>,
): String? =
  when {
    kind == SecretKind.PIN && PinEntryLogic.isLongEnough(pin) -> pin
    kind == SecretKind.PATTERN && PatternLockLogic.isLongEnough(pattern) -> PatternLockLogic.serialize(pattern)
    else -> null
  }

/** Without [attemptsLeft], only the server can check the next entry. */
internal fun wrongSecretMessage(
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

/** How long no entry is accepted, in minutes and seconds. */
@Composable
internal fun secretWaitText(seconds: Int): String =
  stringResource(R.string.unlock_wait, seconds / SECONDS_PER_MINUTE, seconds % SECONDS_PER_MINUTE)
