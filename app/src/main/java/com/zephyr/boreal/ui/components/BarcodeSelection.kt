package com.zephyr.boreal.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import java.util.concurrent.atomic.AtomicBoolean

/** A barcode the camera sees now; [box] is in the coordinates of the preview view. */
data class BarcodeCandidate(
  val value: String,
  val box: Rect,
)

/** Which of the barcodes in view the user means. */
object BarcodeSelection {
  /**
   * The barcode the reticle is aimed at: the one whose box holds [reticle] (of several, the one whose
   * centre is nearest), or else the nearest one that is within [maxDistance] of it.
   */
  fun select(
    candidates: List<BarcodeCandidate>,
    reticle: Offset,
    maxDistance: Float,
  ): BarcodeCandidate? {
    val under = candidates.filter { reticle in it.box }

    if (under.isNotEmpty()) {
      return under.minBy { (it.box.center - reticle).getDistance() }
    }

    return candidates
      .map { it to distanceToBox(it.box, reticle) }
      .filter { (_, distance) -> distance <= maxDistance }
      .minByOrNull { (_, distance) -> distance }
      ?.first
  }

  /** The barcode a tap at [point] is on, with [slop] of room around each box; the smallest if several. */
  fun hit(
    candidates: List<BarcodeCandidate>,
    point: Offset,
    slop: Float,
  ): BarcodeCandidate? =
    candidates
      .filter { point in it.box.inflate(slop) }
      .minByOrNull { it.box.width * it.box.height }

  private fun distanceToBox(
    box: Rect,
    point: Offset,
  ): Float {
    val dx = maxOf(box.left - point.x, 0f, point.x - box.right)
    val dy = maxOf(box.top - point.y, 0f, point.y - box.bottom)

    return Offset(dx, dy).getDistance()
  }
}

/** Lets one commit through, as the scanner has always committed a single code. */
class BarcodeCommitLatch {
  private val committed = AtomicBoolean(false)

  fun tryCommit(): Boolean = committed.compareAndSet(false, true)
}
