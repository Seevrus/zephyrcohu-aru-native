package com.zephyr.boreal.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.zephyr.boreal.ui.theme.BorealColors
import kotlin.math.ceil

private const val GRID = PatternLockLogic.GRID
private const val DOT_COUNT = GRID * GRID
private const val HIT_RADIUS_OF_CELL = 0.35f
private const val DOT_RADIUS_OF_CELL = 0.07f
private const val SAMPLE_STEP_OF_CELL = 0.1f
private const val SELECTED_DOT_RADIUS_OF_CELL = 0.11f
private val LINE_WIDTH = 6.dp

/**
 * A 3x3 pattern lock, drawn in one stroke: each dot is visited once, and a line follows the finger.
 * The pattern is [pattern], dots numbered 1-9 row by row, in visit order; [onPatternFinished] is
 * called when the finger is lifted. There is no other way to enter one; the PIN is the alternative
 * for whoever cannot draw.
 */
@Composable
fun PatternLock(
  pattern: List<Int>,
  onPatternChange: (List<Int>) -> Unit,
  onPatternFinished: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val change by rememberUpdatedState(onPatternChange)
  val finished by rememberUpdatedState(onPatternFinished)
  var side by remember { mutableFloatStateOf(0f) }
  var finger by remember { mutableStateOf<Offset?>(null) }

  Box(
    modifier =
      modifier
        .aspectRatio(1f)
        .testTag("pattern_lock")
        .onSizeChanged { side = it.width.toFloat() }
        .pointerInput(enabled) {
          if (!enabled) return@pointerInput
          awaitEachGesture {
            val hitRadius = side / GRID * HIT_RADIUS_OF_CELL
            drawStroke(side, hitRadius, onFinger = { finger = it }, onDraw = { change(it) }, onLift = { finished() })
          }
        },
  ) {
    PatternCanvas(pattern = pattern, finger = finger)
  }
}

/**
 * One stroke of the finger, from touching down to lifting. A tap draws nothing and leaves what is
 * there alone: the pattern is drawn, as it is when the phone itself is unlocked.
 */
private suspend fun AwaitPointerEventScope.drawStroke(
  side: Float,
  hitRadius: Float,
  onFinger: (Offset?) -> Unit,
  onDraw: (List<Int>) -> Unit,
  onLift: () -> Unit,
) {
  val down = awaitFirstDown()
  val slop = awaitTouchSlopOrCancellation(down.id) { moved, _ -> moved.consume() } ?: return

  var drawn = listOfNotNull(PatternLockLogic.dotAt(down.position.x, down.position.y, side, hitRadius))
  var previous = down.position
  // A fast finger skips from one sample to the next, so the dots in between are looked up too.
  val moveTo = { position: Offset ->
    val steps = ceil((position - previous).getDistance() / (side / GRID * SAMPLE_STEP_OF_CELL)).toInt()
    for (step in 1..maxOf(steps, 1)) {
      val point = lerp(previous, position, step / maxOf(steps, 1).toFloat())
      PatternLockLogic.dotAt(point.x, point.y, side, hitRadius)?.let { drawn = PatternLockLogic.append(drawn, it) }
    }
    previous = position
    onFinger(position)
    onDraw(drawn)
  }
  moveTo(slop.position)
  drag(slop.id) { moved ->
    moved.consume()
    moveTo(moved.position)
  }
  onFinger(null)
  onLift()
}

@Composable
private fun PatternCanvas(
  pattern: List<Int>,
  finger: Offset?,
) {
  Canvas(modifier = Modifier.fillMaxSize()) {
    val cell = size.width / GRID
    val centerOf = { dot: Int ->
      Offset(((dot - 1) % GRID + HALF) * cell, ((dot - 1) / GRID + HALF) * cell)
    }
    val lineWidth = LINE_WIDTH.toPx()

    pattern.zipWithNext().forEach { (from, to) ->
      drawLine(BorealColors.Ok, centerOf(from), centerOf(to), lineWidth)
    }
    val last = pattern.lastOrNull()
    if (finger != null && last != null) {
      drawLine(BorealColors.Ok, centerOf(last), finger, lineWidth)
    }

    for (dot in 1..DOT_COUNT) {
      val isSelected = dot in pattern
      drawCircle(
        color = if (isSelected) BorealColors.Ok else BorealColors.White,
        radius = cell * if (isSelected) SELECTED_DOT_RADIUS_OF_CELL else DOT_RADIUS_OF_CELL,
        center = centerOf(dot),
      )
      if (isSelected) {
        drawCircle(
          color = BorealColors.Ok,
          radius = cell * HIT_RADIUS_OF_CELL * HALF,
          center = centerOf(dot),
          style = Stroke(width = lineWidth / 2),
        )
      }
    }
  }
}

private const val HALF = 0.5f
