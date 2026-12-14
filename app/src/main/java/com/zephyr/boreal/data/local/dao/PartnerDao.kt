package com.zephyr.boreal.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.zephyr.boreal.data.local.PartnerEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PartnerDao {
  @Query("SELECT * FROM partners")
  fun getAllPartners(): Flow<List<PartnerEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPartners(partners: List<PartnerEntity>)

  @Query("DELETE FROM partners")
  suspend fun clearPartners()

  /** The server's answer is the whole list: what it no longer serves has to go. */
  @Transaction
  suspend fun replacePartners(partners: List<PartnerEntity>) {
    clearPartners()
    insertPartners(partners)
  }
}
