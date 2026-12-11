package com.zephyr.boreal.domain.utils

import com.zephyr.boreal.domain.model.StorageListItem

/**
 * The loading rule confirmed for ZB-21: neither the driver's store nor the primary store may end
 * below `min(0, quantity at load start)`. So no more can be given back than the driver holds, and no
 * more can be taken than the primary holds. A negative quantity cannot get worse. A missing
 * quantity counts as zero.
 */
fun loadChangeRange(
  ownQuantity: Double?,
  primaryQuantity: Double?,
): IntRange {
  val own = (ownQuantity ?: 0.0).toInt()
  val primary = (primaryQuantity ?: 0.0).toInt()
  return -own.coerceAtLeast(0)..primary.coerceAtLeast(0)
}

/**
 * ZB-21: an article is listed, with all its expirations, as long as the driver's or the primary
 * store has a non-zero quantity of any of them, or it has a pending change.
 */
fun visibleStorageItems(items: List<StorageListItem>): List<StorageListItem> {
  val visibleItemIds =
    items
      .filter {
        (it.originalQuantity ?: 0.0) != 0.0 || (it.primaryStoreQuantity ?: 0.0) != 0.0 || it.quantityChange != null
      }.mapTo(mutableSetOf()) { it.itemId }
  return items.filter { it.itemId in visibleItemIds }
}
