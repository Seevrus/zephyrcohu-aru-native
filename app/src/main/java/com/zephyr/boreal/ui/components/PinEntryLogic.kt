package com.zephyr.boreal.ui.components

/** The rules of the PIN pad, apart from the drawing. The server accepts 6 to 32 digits. */
object PinEntryLogic {
  const val MIN_DIGITS = 6
  const val MAX_DIGITS = 12

  fun append(
    pin: String,
    digit: Char,
  ): String = if (pin.length >= MAX_DIGITS) pin else pin + digit

  fun backspace(pin: String): String = pin.dropLast(1)

  fun isLongEnough(pin: String): Boolean = pin.length >= MIN_DIGITS
}
