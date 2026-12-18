package com.zephyr.boreal.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BarcodeSelectionTest {
  private val reticle = Offset(500f, 500f)

  private fun candidate(
    value: String,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
  ) = BarcodeCandidate(value, Rect(left, top, right, bottom))

  @Test
  fun `no candidates, nothing is selected`() {
    assertNull(BarcodeSelection.select(emptyList(), reticle, maxDistance = 100f))
  }

  @Test
  fun `the barcode under the reticle is selected`() {
    val under = candidate("under", 400f, 450f, 600f, 550f)
    val beside = candidate("beside", 650f, 450f, 850f, 550f)

    assertEquals(under, BarcodeSelection.select(listOf(beside, under), reticle, maxDistance = 100f))
  }

  @Test
  fun `of overlapping boxes under the reticle the one whose centre is nearer is selected`() {
    val wide = candidate("wide", 300f, 400f, 1100f, 600f)
    val near = candidate("near", 450f, 450f, 560f, 560f)

    assertEquals(near, BarcodeSelection.select(listOf(wide, near), reticle, maxDistance = 100f))
    assertEquals(near, BarcodeSelection.select(listOf(near, wide), reticle, maxDistance = 100f))
  }

  @Test
  fun `with none under the reticle the nearest one within the threshold is selected`() {
    val close = candidate("close", 560f, 450f, 700f, 550f)
    val farther = candidate("farther", 300f, 100f, 400f, 200f)

    assertEquals(close, BarcodeSelection.select(listOf(farther, close), reticle, maxDistance = 100f))
  }

  @Test
  fun `a barcode farther than the threshold is not selected`() {
    val far = candidate("far", 700f, 450f, 800f, 550f)

    assertNull(BarcodeSelection.select(listOf(far), reticle, maxDistance = 100f))
  }

  @Test
  fun `a tap on a barcode hits it`() {
    val code = candidate("code", 400f, 400f, 600f, 600f)

    assertEquals(code, BarcodeSelection.hit(listOf(code), Offset(450f, 580f), slop = 0f))
  }

  @Test
  fun `a tap just outside a barcode hits it within the slop and misses beyond it`() {
    val code = candidate("code", 400f, 400f, 600f, 600f)

    assertEquals(code, BarcodeSelection.hit(listOf(code), Offset(610f, 500f), slop = 16f))
    assertNull(BarcodeSelection.hit(listOf(code), Offset(630f, 500f), slop = 16f))
  }

  @Test
  fun `a tap on overlapping barcodes hits the smaller one`() {
    val big = candidate("big", 100f, 100f, 900f, 900f)
    val small = candidate("small", 450f, 450f, 550f, 550f)

    assertEquals(small, BarcodeSelection.hit(listOf(big, small), Offset(500f, 500f), slop = 0f))
  }

  @Test
  fun `a tap away from every barcode hits nothing`() {
    val code = candidate("code", 400f, 400f, 600f, 600f)

    assertNull(BarcodeSelection.hit(listOf(code), Offset(50f, 50f), slop = 16f))
    assertNull(BarcodeSelection.hit(emptyList(), Offset(50f, 50f), slop = 16f))
  }

  @Test
  fun `the commit latch lets only the first commit through`() {
    val latch = BarcodeCommitLatch()

    assertTrue(latch.tryCommit())
    assertFalse(latch.tryCommit())
    assertFalse(latch.tryCommit())
  }
}
