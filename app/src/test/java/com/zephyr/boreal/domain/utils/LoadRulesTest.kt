package com.zephyr.boreal.domain.utils

import com.zephyr.boreal.domain.model.StorageListItem
import com.zephyr.boreal.ui.screens.resolveQuantityChange
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LoadRulesTest {
  private data class Case(
    val own: Double?,
    val primary: Double?,
    val range: IntRange,
  )

  /** Own and primary stock positive, zero and negative (ZB-21). */
  private val cases =
    listOf(
      Case(own = 5.0, primary = 7.0, range = -5..7),
      Case(own = 5.0, primary = 0.0, range = -5..0),
      Case(own = 5.0, primary = -3.0, range = -5..0),
      Case(own = 0.0, primary = 7.0, range = 0..7),
      Case(own = 0.0, primary = 0.0, range = 0..0),
      Case(own = 0.0, primary = -3.0, range = 0..0),
      Case(own = -3.0, primary = 7.0, range = 0..7),
      Case(own = -3.0, primary = 0.0, range = 0..0),
      Case(own = -3.0, primary = -3.0, range = 0..0),
      Case(own = null, primary = null, range = 0..0),
    )

  @Test
  fun `a typed change is clamped to what neither store may fall below`() {
    cases.forEach { case ->
      fun resolve(input: Int) = resolveQuantityChange("$input", case.own, case.primary)

      assertEquals(case.range.first.takeIf { it != 0 }, resolve(-100), "below, $case")
      assertEquals(case.range.last.takeIf { it != 0 }, resolve(100), "above, $case")
      assertEquals((-2).takeIf { case.range.first <= -2 } ?: case.range.first.takeIf { it != 0 }, resolve(-2), "$case")
      assertEquals(2.takeIf { case.range.last >= 2 } ?: case.range.last.takeIf { it != 0 }, resolve(2), "$case")
    }
  }

  private fun row(
    itemId: Int,
    expirationId: Int,
    own: Double?,
    primary: Double?,
    change: Int? = null,
  ) = StorageListItem(
    itemId = itemId,
    expirationId = expirationId,
    articleNumber = "ART$itemId",
    name = "Item $itemId",
    expiresAt = "202701",
    itemBarcode = "",
    expirationBarcode = "",
    unitName = "db",
    primaryStoreQuantity = primary,
    originalQuantity = own,
    quantityChange = change,
  )

  @Test
  fun `an article is shown with all its expirations when either store has stock of any of them`() {
    val items =
      listOf(
        row(itemId = 1, expirationId = 11, own = 2.0, primary = null),
        row(itemId = 1, expirationId = 12, own = null, primary = null),
        row(itemId = 2, expirationId = 21, own = 0.0, primary = 4.0),
        row(itemId = 3, expirationId = 31, own = -1.0, primary = 0.0),
        row(itemId = 4, expirationId = 41, own = null, primary = -1.0),
        row(itemId = 5, expirationId = 51, own = 0.0, primary = 0.0),
        row(itemId = 5, expirationId = 52, own = null, primary = null),
        row(itemId = 6, expirationId = 61, own = 0.0, primary = 0.0, change = 1),
      )

    assertEquals(listOf(11, 12, 21, 31, 41, 61), visibleStorageItems(items).map { it.expirationId })
  }
}
