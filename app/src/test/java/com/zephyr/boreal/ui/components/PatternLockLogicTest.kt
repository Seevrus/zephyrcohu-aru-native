package com.zephyr.boreal.ui.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PatternLockLogicTest {
  @Test
  fun `a pattern serializes to its dots in visit order`() {
    assertEquals("14789", PatternLockLogic.serialize(listOf(1, 4, 7, 8, 9)))
  }

  @Test
  fun `a dot that was visited is not added again`() {
    val pattern = PatternLockLogic.append(listOf(1, 2, 3), 2)

    assertEquals(listOf(1, 2, 3), pattern)
  }

  @Test
  fun `a new dot is added at the end`() {
    assertEquals(listOf(1, 2, 3, 6), PatternLockLogic.append(listOf(1, 2, 3), 6))
  }

  @Test
  fun `a pattern needs at least five dots`() {
    assertFalse(PatternLockLogic.isLongEnough(listOf(1, 2, 3, 6)))
    assertTrue(PatternLockLogic.isLongEnough(listOf(1, 2, 3, 6, 9)))
  }

  @Test
  fun `the dots are numbered one to nine row by row`() {
    // A 300 px square: cells of 100 px, so the centers are at 50, 150 and 250.
    assertEquals(1, PatternLockLogic.dotAt(50f, 50f, 300f, 30f))
    assertEquals(3, PatternLockLogic.dotAt(250f, 50f, 300f, 30f))
    assertEquals(5, PatternLockLogic.dotAt(150f, 150f, 300f, 30f))
    assertEquals(7, PatternLockLogic.dotAt(50f, 250f, 300f, 30f))
    assertEquals(9, PatternLockLogic.dotAt(250f, 250f, 300f, 30f))
  }

  @Test
  fun `a touch has to land on a dot`() {
    assertEquals(1, PatternLockLogic.dotAt(70f, 50f, 300f, 30f))
    assertNull(PatternLockLogic.dotAt(100f, 100f, 300f, 30f))
    assertNull(PatternLockLogic.dotAt(-10f, 50f, 300f, 30f))
    assertNull(PatternLockLogic.dotAt(350f, 50f, 300f, 30f))
  }
}
