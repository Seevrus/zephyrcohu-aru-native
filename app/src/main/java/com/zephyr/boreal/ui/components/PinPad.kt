package com.zephyr.boreal.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zephyr.boreal.R
import com.zephyr.boreal.ui.theme.BorealColors
import com.zephyr.boreal.ui.theme.BorealFontSizes
import com.zephyr.boreal.ui.theme.NunitoSansFamily

private val KEY_SIZE = 72.dp
private val DOT_SIZE = 16.dp
private val KEYPAD_ROWS = listOf("123", "456", "789")

/**
 * A numeric keypad with masked entry: a dot per digit, never the digits themselves. [pin] is what
 * has been typed so far.
 */
@Composable
fun PinPad(
  pin: String,
  onDigit: (Char) -> Unit,
  onBackspace: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    PinDots(length = pin.length)

    KEYPAD_ROWS.forEach { digits ->
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        digits.forEach { digit -> PinKey(label = digit.toString(), enabled = enabled, onClick = { onDigit(digit) }) }
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Box(modifier = Modifier.size(KEY_SIZE))
      PinKey(label = "0", enabled = enabled, onClick = { onDigit('0') })
      PinKey(
        label = "⌫",
        enabled = enabled,
        onClick = onBackspace,
        description = stringResource(R.string.pin_pad_delete),
        tag = "pin_backspace",
      )
    }
  }
}

@Composable
private fun PinDots(length: Int) {
  val description = stringResource(R.string.pin_pad_digits_entered, length)
  Row(
    modifier = Modifier.semantics { contentDescription = description }.testTag("pin_dots"),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    repeat(maxOf(PinEntryLogic.MIN_DIGITS, length)) { index ->
      val dotModifier = Modifier.size(DOT_SIZE).testTag("pin_dot_$index")
      if (index < length) {
        Box(modifier = dotModifier.background(BorealColors.White, CircleShape))
      } else {
        Box(modifier = dotModifier.border(2.dp, BorealColors.White, CircleShape))
      }
    }
  }
}

@Composable
private fun PinKey(
  label: String,
  enabled: Boolean,
  onClick: () -> Unit,
  description: String? = null,
  tag: String = "pin_key_$label",
) {
  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(36.dp),
    color = BorealColors.Neutral,
    modifier =
      Modifier
        .size(KEY_SIZE)
        .testTag(tag)
        .semantics { description?.let { contentDescription = it } },
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = label,
        color = BorealColors.White,
        fontFamily = NunitoSansFamily,
        fontWeight = FontWeight.Bold,
        fontSize = BorealFontSizes.Title,
      )
    }
  }
}
