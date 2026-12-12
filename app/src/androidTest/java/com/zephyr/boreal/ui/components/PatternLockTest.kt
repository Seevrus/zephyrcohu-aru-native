package com.zephyr.boreal.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.InjectionScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.zephyr.boreal.ui.theme.BorealTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PatternLockTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private var pattern by mutableStateOf(emptyList<Int>())
  private var finished = 0

  private fun show() {
    composeTestRule.setContent {
      BorealTheme {
        PatternLock(
          pattern = pattern,
          onPatternChange = { pattern = it },
          onPatternFinished = { finished++ },
        )
      }
    }
  }

  // The center of a dot, as a fraction of the component: columns and rows at 1/6, 3/6 and 5/6.
  private fun InjectionScope.center(dot: Int) =
    percentOffset(((dot - 1) % 3 * 2 + 1) / 6f, ((dot - 1) / 3 * 2 + 1) / 6f)

  private fun drag(vararg dots: Int) {
    composeTestRule.onNodeWithTag("pattern_lock").performTouchInput {
      down(center(dots.first()))
      dots.drop(1).forEach { moveTo(center(it)) }
      up()
    }
  }

  @Test
  fun draggingAcrossDotsDrawsThePatternInVisitOrder() {
    show()

    drag(1, 2, 3, 6, 9)

    assertEquals(listOf(1, 2, 3, 6, 9), pattern)
    assertEquals("12369", PatternLockLogic.serialize(pattern))
    assertEquals(1, finished)
  }

  @Test
  fun aDotIsNotVisitedTwice() {
    show()

    drag(1, 2, 5, 2, 1)

    assertEquals(listOf(1, 2, 5), pattern)
  }

  @Test
  fun aFastDragStillCatchesTheDotsInBetween() {
    show()

    // 1 to 3 in one jump passes over 2.
    drag(1, 3)

    assertEquals(listOf(1, 2, 3), pattern)
  }

  @Test
  fun aNewDragStartsANewPattern() {
    show()
    drag(1, 2, 3)

    drag(7, 8, 9)

    assertEquals(listOf(7, 8, 9), pattern)
    assertEquals(2, finished)
  }

  @Test
  fun tappingTheDotsInOrderBuildsThePatternWithoutFinishing() {
    show()

    listOf(5, 6, 9).forEach { composeTestRule.onNodeWithTag("pattern_dot_$it").performClick() }

    assertEquals(listOf(5, 6, 9), pattern)
    assertEquals(0, finished)
  }

  @Test
  fun aDotTappedTwiceIsAddedOnce() {
    show()

    repeat(2) { composeTestRule.onNodeWithTag("pattern_dot_4").performClick() }

    assertEquals(listOf(4), pattern)
  }
}
