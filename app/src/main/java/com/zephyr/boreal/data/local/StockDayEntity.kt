package com.zephyr.boreal.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/** The latest stock-day snapshot of a store, as JSON. */
@Entity(tableName = "stock_days")
data class StockDayEntity(
  @PrimaryKey val storeId: Int,
  val snapshot: String,
)
