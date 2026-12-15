package com.zephyr.boreal.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.zephyr.boreal.data.local.StockDayEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StockDayDao {
  @Query("SELECT * FROM stock_days WHERE storeId = :storeId")
  fun getStockDay(storeId: Int): Flow<StockDayEntity?>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertStockDay(stockDay: StockDayEntity)
}
