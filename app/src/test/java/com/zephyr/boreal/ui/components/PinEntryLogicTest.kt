package com.zephyr.boreal.ui.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PinEntryLogicTest {
  @Test
  fun `digits are appended`() {
    assertEquals("123", PinEntryLogic.append("12", '3'))
  }

  @Test
  fun `a pin has at most twelve digits`() {
    assertEquals("123456789012", PinEntryLogic.append("123456789012", '3'))
  }

  @Test
  fun `backspace removes the last digit`() {
    assertEquals("12", PinEntryLogic.backspace("123"))
    assertEquals("", PinEntryLogic.backspace(""))
  }

  @Test
  fun `a pin needs at least six digits`() {
    assertFalse(PinEntryLogic.isLongEnough("12345"))
    assertTrue(PinEntryLogic.isLongEnough("123456"))
  }
}
