package com.zephyr.boreal.ui.components

import kotlin.math.hypot

/** The rules of the 3x3 pattern, apart from the drawing: which dot is hit, and what is a pattern. */
object PatternLockLogic {
  const val MIN_DOTS = 5
  const val GRID = 3

  /** A dot is visited at most once, so a dot already in the pattern changes nothing. */
  fun append(
    pattern: List<Int>,
    dot: Int,
  ): List<Int> = if (dot in pattern) pattern else pattern + dot

  fun isLongEnough(pattern: List<Int>): Boolean = pattern.size >= MIN_DOTS

  /** The dots, numbered 1-9 row by row, in the order they were visited. */
  fun serialize(pattern: List<Int>): String = pattern.joinToString("")

  /**
   * The dot whose circle of [radius] contains the touch, for a square drawing area of [side].
   * Null when the touch is outside the area or between the dots.
   */
  fun dotAt(
    x: Float,
    y: Float,
    side: Float,
    radius: Float,
  ): Int? {
    if (x !in 0f..<side || y !in 0f..<side) return null

    val cell = side / GRID
    val column = (x / cell).toInt()
    val row = (y / cell).toInt()
    val distance = hypot(x - (column + HALF) * cell, y - (row + HALF) * cell)

    return if (distance <= radius) row * GRID + column + 1 else null
  }

  private const val HALF = 0.5f
}
