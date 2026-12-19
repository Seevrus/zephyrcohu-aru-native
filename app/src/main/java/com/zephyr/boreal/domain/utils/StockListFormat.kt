package com.zephyr.boreal.domain.utils

private const val EXPIRY_LENGTH = 6
private const val YEAR_LENGTH = 4
private const val MONTH_LENGTH = 2

/** An expiry of `yyyyMM` as `yyyy-MM`, the way the receipts print it. */
fun displayExpiry(expiresAt: String): String =
  expiresAt.take(EXPIRY_LENGTH).let {
    if (it.length == EXPIRY_LENGTH) "${it.take(YEAR_LENGTH)}-${it.takeLast(MONTH_LENGTH)}" else it
  }
