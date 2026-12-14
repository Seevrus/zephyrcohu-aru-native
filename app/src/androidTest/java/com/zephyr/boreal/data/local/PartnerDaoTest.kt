package com.zephyr.boreal.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.zephyr.boreal.domain.model.InvoiceType
import com.zephyr.boreal.domain.model.PartnerType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** A partner Integra deactivated is missing from the next answer, and has to leave the cache. */
@RunWith(AndroidJUnit4::class)
class PartnerDaoTest {
  private lateinit var database: BorealDatabase

  @Before
  fun setUp() {
    database =
      Room
        .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), BorealDatabase::class.java)
        .build()
  }

  @After
  fun tearDown() {
    database.close()
  }

  @Test
  fun replacingThePartnersDropsTheOnesNoLongerServed() =
    runBlocking {
      val dao = database.partnerDao()
      dao.replacePartners(listOf(partner(1), partner(2)))

      dao.replacePartners(listOf(partner(2)))

      assertEquals(listOf(partner(2)), dao.getAllPartners().first())
    }

  private fun partner(id: Int) =
    PartnerEntity(
      id = id,
      code = "CODE$id",
      siteCode = "0001",
      type = PartnerType.PRIVATE_PERSON,
      isActive = true,
      vatNumber = null,
      invoiceType = InvoiceType.PAPER,
      invoiceCopies = 1,
      paymentDays = 0,
      iban = null,
      bankAccount = null,
      phoneNumber = null,
      email = null,
      locations = emptyList(),
      priceList = null,
      createdAt = "",
      updatedAt = "",
    )
}
