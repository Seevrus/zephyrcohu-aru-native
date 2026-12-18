package com.zephyr.boreal.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.zephyr.boreal.R
import com.zephyr.boreal.ui.theme.BorealTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BarcodeCaptureContentTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private val context = InstrumentationRegistry.getInstrumentation().targetContext
  private val shutter get() = composeTestRule.onNodeWithContentDescription(context.getString(R.string.scanner_shutter))

  private val scanned = mutableListOf<String>()
  private val focused = mutableListOf<Offset>()
  private val candidates = mutableStateOf<List<BarcodeCandidate>>(emptyList())

  /** The preview is 400 x 400 dp, so its reticle is at (200, 200) dp. */
  private fun dp(value: Float) = with(composeTestRule.density) { value.dp.toPx() }

  private fun box(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
  ) = Rect(dp(left), dp(top), dp(right), dp(bottom))

  private val underReticle get() = BarcodeCandidate("UNDER-1", box(150f, 150f, 250f, 250f))
  private val aside get() = BarcodeCandidate("ASIDE-2", box(300f, 150f, 380f, 250f))

  private fun setContent() {
    composeTestRule.setContent {
      BorealTheme {
        Box(modifier = Modifier.size(400.dp)) {
          BarcodeCaptureContent(
            candidates = candidates.value,
            onBarcodeScanned = { scanned.add(it) },
            onFocusAt = { focused.add(it) },
            modifier = Modifier.size(400.dp),
          )
        }
      }
    }
  }

  @Test
  fun theShutterIsDisabledWithNoBarcodeInView() {
    setContent()

    shutter.assertIsNotEnabled()
  }

  @Test
  fun theBarcodeUnderTheReticleIsShownAndEnablesTheShutter() {
    candidates.value = listOf(aside, underReticle)
    setContent()

    shutter.assertIsEnabled()
    composeTestRule.onNodeWithText("UNDER-1").assertExists()
  }

  @Test
  fun nothingIsCommittedUntilTheUserTaps() {
    candidates.value = listOf(underReticle)
    setContent()

    composeTestRule.mainClock.advanceTimeBy(2_000)

    assertTrue(scanned.isEmpty())
  }

  @Test
  fun theShutterCommitsTheHighlightedBarcodeOnceAfterTheFreeze() {
    candidates.value = listOf(aside, underReticle)
    composeTestRule.mainClock.autoAdvance = false
    setContent()

    shutter.performClick()
    composeTestRule.mainClock.advanceTimeBy(300)
    assertTrue(scanned.isEmpty())

    composeTestRule.mainClock.advanceTimeBy(300)
    assertEquals(listOf("UNDER-1"), scanned)

    shutter.performClick()
    composeTestRule.mainClock.advanceTimeBy(1_000)
    assertEquals(listOf("UNDER-1"), scanned)
  }

  @Test
  fun aTapOnAnOutlineCommitsThatBarcode() {
    candidates.value = listOf(aside, underReticle)
    composeTestRule.mainClock.autoAdvance = false
    setContent()

    composeTestRule.onNodeWithTag(BARCODE_CAPTURE_TAG).performTouchInput { click(Offset(dp(340f), dp(200f))) }
    composeTestRule.mainClock.advanceTimeBy(1_000)

    assertEquals(listOf("ASIDE-2"), scanned)
  }

  @Test
  fun aTapElsewhereFocusesAndCommitsNothing() {
    candidates.value = listOf(aside, underReticle)
    composeTestRule.mainClock.autoAdvance = false
    setContent()

    val point = Offset(dp(60f), dp(60f))
    composeTestRule.onNodeWithTag(BARCODE_CAPTURE_TAG).performTouchInput { click(point) }
    composeTestRule.mainClock.advanceTimeBy(1_000)

    assertEquals(listOf(point), focused)
    assertTrue(scanned.isEmpty())
  }

  @Test
  fun theChosenBarcodeStaysChosenWhileTheCameraMovesOn() {
    candidates.value = listOf(underReticle)
    composeTestRule.mainClock.autoAdvance = false
    setContent()

    shutter.performClick()
    candidates.value = listOf(aside)
    composeTestRule.mainClock.advanceTimeBy(1_000)

    assertEquals(listOf("UNDER-1"), scanned)
  }
}
