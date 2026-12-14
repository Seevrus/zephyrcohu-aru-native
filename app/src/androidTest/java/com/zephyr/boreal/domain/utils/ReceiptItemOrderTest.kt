package com.zephyr.boreal.domain.utils

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.zephyr.boreal.domain.model.Company
import com.zephyr.boreal.domain.model.Receipt
import com.zephyr.boreal.domain.model.ReceiptBuyer
import com.zephyr.boreal.domain.model.ReceiptItem
import com.zephyr.boreal.domain.model.ReceiptVendor
import com.zephyr.boreal.domain.model.User
import com.zephyr.boreal.domain.model.UserState
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Item names in the order both receipt builders must print them. Runs on a device because the JVM's
 * collator orders some of them differently from Android's (ICU), which the backend matches.
 */
@RunWith(AndroidJUnit4::class)
class ReceiptItemOrderTest {
  @Test
  fun itemsArePrintedInTheOrderSharedWithTheBackend() {
    val resource = requireNotNull(javaClass.getResource("/receipt-text/ordering.json"))
    val names = JSONObject(resource.readText()).getJSONArray("names")
    val expected = List(names.length()) { names.getString(it) }

    val text = PrintReceiptTextBuilder.build(false, user, receipt(expected.reversed()))

    val printed =
      text
        .lines()
        .filter { Regex("""^\d{3}\|.*""").matches(it) }
        .map { it.substring(NAME_COLUMN).trimEnd() }
    assertEquals(expected, printed)
  }

  private val company =
    Company(
      id = 1,
      name = "Zephyr Bt.",
      code = "ZEP",
      country = "HU",
      postalCode = "2030",
      city = "Érd",
      address = "Fő utca 12.",
      felir = "FELIR1234",
      vatNumber = "12345678-2-13",
      iban = "HU42",
      bankAccount = "11111111",
    )

  private val user =
    User(
      id = 1,
      userName = "teszt",
      state = UserState.ON_ROUND,
      name = "Teszt Elek",
      phoneNumber = null,
      isDev = false,
      roles = emptyList(),
      storeInUseId = null,
      storeOwnedId = null,
      lastActive = "2026-12-01T00:00:00Z",
      createdAt = "2026-12-01T00:00:00Z",
      updatedAt = "2026-12-01T00:00:00Z",
      company = company,
      lastRound = null,
    )

  private fun receipt(itemNames: List<String>) =
    Receipt(
      id = 1,
      companyId = 1,
      companyCode = "ZEP",
      partnerId = 1,
      partnerCode = "000001",
      partnerSiteCode = "0001",
      serialNumber = 1,
      yearCode = 26,
      cancelSerialNumber = null,
      cancelYearCode = null,
      vendor =
        ReceiptVendor("Zephyr Bt.", "HU", "2030", "Érd", "Fő utca 12.", "FELIR1234", "HU42", "1", "1"),
      buyer = ReceiptBuyer(1, "Vevő", "HU", "1111", "Budapest", "Utca 1.", "", "", "", "", "", null, null, null),
      invoiceDate = "2026-12-01",
      fulfillmentDate = "2026-12-01",
      paidDate = "2026-12-01",
      user = null,
      items =
        itemNames.mapIndexed { index, name ->
          ReceiptItem(index, "C1", name, 1.0, "db", 100.0, 100.0, "27", 27.0, 127.0, null, "210690", "270630")
        },
      quantity = itemNames.size.toDouble(),
      netAmount = 0.0,
      vatAmount = 0.0,
      grossAmount = 0.0,
      roundAmount = 0.0,
      roundedAmount = 0.0,
      lastDownloadedAt = null,
      createdAt = "2026-12-01T00:00:00Z",
      updatedAt = "2026-12-01T00:00:00Z",
    )

  private companion object {
    // "001|" + CN code (7), article number (6) and expiry (7), each followed by a space.
    const val NAME_COLUMN = 27
  }
}
