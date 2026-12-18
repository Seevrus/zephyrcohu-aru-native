package com.zephyr.boreal.domain.utils

import com.zephyr.boreal.domain.model.Receipt
import com.zephyr.boreal.domain.model.ReceiptBuyer
import com.zephyr.boreal.domain.model.ReceiptVendor
import com.zephyr.boreal.domain.model.Round
import com.zephyr.boreal.domain.model.RoundPartnerList
import com.zephyr.boreal.domain.model.RoundReceipt
import com.zephyr.boreal.domain.model.RoundReceiptBuyer
import com.zephyr.boreal.domain.model.RoundStore
import com.zephyr.boreal.domain.model.RoundUser
import com.zephyr.boreal.domain.model.Settlement
import com.zephyr.boreal.domain.model.SettlementRound
import com.zephyr.boreal.domain.model.User
import com.zephyr.boreal.domain.model.UserState
import com.zephyr.boreal.domain.model.dayTotals
import com.zephyr.boreal.domain.model.toSettlementReceipt
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class PrintEndErrandTextBuilderTest {
  private val today = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy.MM.dd."))
  private val todayRowFormat = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy.MM.dd"))

  private val user =
    User(
      id = 1,
      userName = "user1",
      state = UserState.ON_ROUND,
      name = "Kovács Béla",
      phoneNumber = null,
      isDev = false,
      roles = emptyList(),
      storeInUseId = 2,
      storeOwnedId = null,
      lastActive = "",
      createdAt = "",
      updatedAt = "",
      company = mock(),
      lastRound = null,
    )

  private val round =
    Round(
      id = 17,
      user = RoundUser(id = 1, userName = "user1", name = "Kovács Béla"),
      store = RoundStore(id = 2, code = "K1", name = "Kamion 1"),
      partnerList = RoundPartnerList(id = 3, name = "Északi kör"),
      yearCode = 2026,
      roundStarted = "2026-01-05",
      roundFinished = "2026-01-06",
      lastSerialNumber = 50,
    )

  private val vendor =
    ReceiptVendor(
      name = "Boreal Kft.",
      country = "HU",
      postalCode = "1000",
      city = "Budapest",
      address = "Fő utca 1.",
      felir = "FELIR1",
      iban = "HU00",
      bankAccount = "11111111",
      vatNumber = "12345678-1-42",
    )

  private fun buildBuyer(
    name: String = "Partner Ltd.",
    vatNumber: String? = "87654321-1-13",
  ) = ReceiptBuyer(
    id = 7,
    name = name,
    country = "HU",
    postalCode = "2000",
    city = "Szentendre",
    address = "Kossuth utca 2.",
    deliveryName = "",
    deliveryCountry = "",
    deliveryPostalCode = "",
    deliveryCity = "",
    deliveryAddress = "",
    iban = null,
    bankAccount = null,
    vatNumber = vatNumber,
  )

  private fun buildReceipt(
    serialNumber: Int,
    cancelSerialNumber: Int? = null,
    cancelYearCode: Int? = null,
    buyerName: String = "Partner Ltd.",
    buyerVatNumber: String? = "87654321-1-13",
    quantity: Double = 1.0,
    roundedAmount: Double = 1000.0,
    isCash: Boolean = true,
  ) = Receipt(
    id = serialNumber,
    companyId = 1,
    companyCode = "BOR",
    partnerId = 7,
    partnerCode = "P007",
    partnerSiteCode = "S001",
    serialNumber = serialNumber,
    yearCode = 26,
    cancelSerialNumber = cancelSerialNumber,
    cancelYearCode = cancelYearCode,
    vendor = vendor,
    buyer = buildBuyer(buyerName, buyerVatNumber),
    invoiceDate = "2026-01-05",
    fulfillmentDate = if (isCash) "2026-01-05" else "2026-01-20",
    paidDate = "2026-01-05",
    user = null,
    quantity = quantity,
    netAmount = roundedAmount,
    vatAmount = 0.0,
    grossAmount = roundedAmount,
    roundAmount = 0.0,
    roundedAmount = roundedAmount,
    lastDownloadedAt = null,
    createdAt = "2026-01-05T00:00:00Z",
    updatedAt = "2026-01-05T00:00:00Z",
  )

  @Test
  fun `header block includes today, user, store, round and date range`() {
    val text = PrintEndErrandTextBuilder.build(emptyList(), round, user)

    assertTrue(text.contains("{b}KÖRELSZÁMOLÓ LISTA | $today{/b}"))
    assertTrue(text.contains("Üzletkötő: user1   Kovács Béla"))
    assertTrue(text.contains("Raktár   : K1      Kamion 1"))
    assertTrue(text.contains("Kör      : 17      Északi kör"))
    assertTrue(text.contains("Kördátum : 2026.01.05 .. 2026.01.06"))
  }

  @Test
  fun `header falls back to today when roundFinished is null`() {
    val ongoingRound = round.copy(roundFinished = null)

    val text = PrintEndErrandTextBuilder.build(emptyList(), ongoingRound, user)

    assertTrue(text.contains("Kördátum : 2026.01.05 .. $todayRowFormat"))
  }

  @Test
  fun `a normal paper receipt renders a K row with the vat number and buyer name`() {
    val receipt = buildReceipt(serialNumber = 42, buyerVatNumber = "87654321-1-13")

    val text = PrintEndErrandTextBuilder.build(listOf(receipt), round, user)

    assertTrue(text.contains("         42 K 87654321-1-13 Partner Ltd.                       1000"))
  }

  @Test
  fun `a receipt paid in cash renders a K row`() {
    val receipt = buildReceipt(serialNumber = 5, isCash = true)

    val text = PrintEndErrandTextBuilder.build(listOf(receipt), round, user)

    assertTrue(text.contains("          5 K 87654321-1-13 Partner Ltd.                       1000"))
  }

  @Test
  fun `a receipt with payment days renders an A row`() {
    val receipt = buildReceipt(serialNumber = 6, isCash = false)

    val text = PrintEndErrandTextBuilder.build(listOf(receipt), round, user)

    assertTrue(text.contains("          6 Á 87654321-1-13 Partner Ltd.                       1000"))
  }

  @Test
  fun `a missing vat number renders a dash`() {
    val receipt = buildReceipt(serialNumber = 7, buyerVatNumber = null)

    val text = PrintEndErrandTextBuilder.build(listOf(receipt), round, user)

    assertTrue(text.contains("          7 K -             Partner Ltd.                       1000"))
  }

  @Test
  fun `a canceled receipt renders two rows, the cancel row negated and signed`() {
    val receipt = buildReceipt(serialNumber = 10, cancelSerialNumber = 11, cancelYearCode = 26, roundedAmount = 500.0)

    val text = PrintEndErrandTextBuilder.build(listOf(receipt), round, user)

    assertTrue(text.contains("         10 K 87654321-1-13 Partner Ltd.                        500"))
    assertTrue(text.contains("         11 K 87654321-1-13 Partner Ltd.                       -500"))
  }

  @Test
  fun `rows sort numerically by serial number, not lexicographically`() {
    val ten = buildReceipt(serialNumber = 10)
    val two = buildReceipt(serialNumber = 2)

    val text = PrintEndErrandTextBuilder.build(listOf(ten, two), round, user)

    val indexOfTwo = text.indexOf("          2 K")
    val indexOfTen = text.indexOf("         10 K")
    assertTrue(indexOfTwo in 0..<indexOfTen)
  }

  @Test
  fun `an over-long buyer name is truncated with an ellipsis`() {
    val receipt = buildReceipt(serialNumber = 1, buyerName = "Nagyon Hosszú Partner Cégnév Kft. Bt.")

    val text = PrintEndErrandTextBuilder.build(listOf(receipt), round, user)

    assertTrue(text.contains(TextPadding.padRightSide("Nagyon Hosszú Partner Cégnév Kft. Bt.", 29)))
    assertTrue(TextPadding.padRightSide("Nagyon Hosszú Partner Cégnév Kft. Bt.", 29).endsWith("..."))
  }

  private fun totalsLine(
    label: String,
    amount: Int,
  ) = "${TextPadding.padRightSide(label, 57)} ${TextPadding.padLeftSide(amount.toString(), 9)}"

  @Test
  fun `totals exclude a canceled receipt's contribution entirely`() {
    val canceled = buildReceipt(serialNumber = 20, cancelSerialNumber = 21, cancelYearCode = 26, roundedAmount = 700.0)
    val normal = buildReceipt(serialNumber = 22, roundedAmount = 300.0, quantity = 2.0)

    val text = PrintEndErrandTextBuilder.build(listOf(canceled, normal), round, user)

    assertTrue(text.contains(totalsLine("Összesen (3 db számla)", 300)))
    assertTrue(
      text.contains(
        "Számlázott készlet összesen: ${TextPadding.padLeftSide("2", 15)} karton, " +
          "${TextPadding.padLeftSide("300", 11)} Ft",
      ),
    )
  }

  @Test
  fun `cash total only accumulates receipts with zero payment days`() {
    val cash = buildReceipt(serialNumber = 30, roundedAmount = 400.0, isCash = true)
    val credit = buildReceipt(serialNumber = 31, roundedAmount = 900.0, isCash = false)

    val text = PrintEndErrandTextBuilder.build(listOf(cash, credit), round, user)

    assertTrue(text.contains(totalsLine("Összesen (2 db számla)", 1300)))
    assertTrue(text.contains(totalsLine("Készpénzes számlák összesen", 400)))
  }

  @Test
  fun `numberOfReceipts counts a canceled receipt as two`() {
    val canceled = buildReceipt(serialNumber = 40, cancelSerialNumber = 41, cancelYearCode = 26)

    val text = PrintEndErrandTextBuilder.build(listOf(canceled), round, user)

    assertTrue(text.contains("Összesen (2 db számla)"))
  }

  @Test
  fun `footer contains the handover signature block and quantity summary`() {
    val text = PrintEndErrandTextBuilder.build(emptyList(), round, user)

    assertTrue(text.contains("A számlákat és a készpénzt:\n\n\n\n"))
    assertTrue(text.contains("átvettem"))
    assertTrue(text.contains("átadtam"))
    assertTrue(text.contains("Számlázott készlet összesen:"))
  }

  private fun buildRoundReceipt(
    serialNumber: Int,
    cancelSerialNumber: Int? = null,
    cancelYearCode: Int? = null,
    buyerName: String = "Partner Ltd.",
    buyerVatNumber: String? = "87654321-1-13",
    quantity: Double = 1.0,
    roundedAmount: Double = 1000.0,
    paymentDays: Int = 0,
  ) = RoundReceipt(
    id = serialNumber,
    serialNumber = serialNumber,
    yearCode = 26,
    cancelSerialNumber = cancelSerialNumber,
    cancelYearCode = cancelYearCode,
    paymentDays = paymentDays,
    buyer = RoundReceiptBuyer(name = buyerName, vatNumber = buyerVatNumber),
    quantity = quantity,
    netAmount = roundedAmount,
    vatAmount = 0.0,
    grossAmount = roundedAmount,
    roundAmount = 0.0,
    roundedAmount = roundedAmount,
  )

  @Test
  fun `historical build reads the header from the round's own user`() {
    val historicalRound = round.copy(receipts = emptyList())

    val text = PrintEndErrandTextBuilder.build(historicalRound)

    assertTrue(text.contains("{b}KÖRELSZÁMOLÓ LISTA | $today{/b}"))
    assertTrue(text.contains("Üzletkötő: user1   Kovács Béla"))
    assertTrue(text.contains("Raktár   : K1      Kamion 1"))
    assertTrue(text.contains("Kör      : 17      Északi kör"))
    assertTrue(text.contains("Kördátum : 2026.01.05 .. 2026.01.06"))
  }

  @Test
  fun `historical build marks a receipt with payment days as A`() {
    val historicalRound = round.copy(receipts = listOf(buildRoundReceipt(serialNumber = 6, paymentDays = 15)))

    val text = PrintEndErrandTextBuilder.build(historicalRound)

    assertTrue(text.contains("          6 Á 87654321-1-13 Partner Ltd.                       1000"))
  }

  @Test
  fun `historical build renders receipts, totals and cancel pairs from the round's own receipts`() {
    val canceled =
      buildRoundReceipt(serialNumber = 20, cancelSerialNumber = 21, cancelYearCode = 26, roundedAmount = 700.0)
    val normal = buildRoundReceipt(serialNumber = 22, roundedAmount = 300.0, quantity = 2.0)
    val historicalRound = round.copy(receipts = listOf(canceled, normal))

    val text = PrintEndErrandTextBuilder.build(historicalRound)

    assertTrue(text.contains("         20 K 87654321-1-13 Partner Ltd.                        700"))
    assertTrue(text.contains("         21 K 87654321-1-13 Partner Ltd.                       -700"))
    assertTrue(text.contains("Összesen (3 db számla)"))
    assertTrue(
      text.contains(
        "Számlázott készlet összesen: ${TextPadding.padLeftSide("2", 15)} karton, " +
          "${TextPadding.padLeftSide("300", 11)} Ft",
      ),
    )
  }

  private val printedAt = LocalDateTime.of(2026, 12, 17, 14, 32)

  private fun settlementRound(
    id: Int,
    isInProgress: Boolean,
    vararg receipts: RoundReceipt,
  ) = SettlementRound(
    round = round.copy(id = id, roundFinished = if (isInProgress) null else "2026-01-05"),
    receipts = receipts.map { it.toSettlementReceipt() },
    isInProgress = isInProgress,
  )

  private fun settlement(vararg rounds: SettlementRound) =
    Settlement(userName = "user1", name = "Kovács Béla", rounds = rounds.toList())

  @Test
  fun `the totals on paper are the totals of the model`() {
    val settlement =
      settlement(
        settlementRound(
          17,
          isInProgress = false,
          buildRoundReceipt(serialNumber = 1, quantity = 2.0, roundedAmount = 100.0),
          buildRoundReceipt(serialNumber = 2, quantity = 1.0, roundedAmount = 200.0, paymentDays = 8),
          buildRoundReceipt(serialNumber = 3, cancelSerialNumber = 4, cancelYearCode = 26, roundedAmount = 50.0),
        ),
      )
    val totals = settlement.dayTotals
    val text = PrintEndErrandTextBuilder.build(settlement, printedAt)

    assertTrue(text.contains("(${totals.numberOfReceipts} db számla)"))
    assertTrue(text.contains("${TextPadding.padLeftSide("${totals.amount.toLong()}", 9)}\n"))
    assertTrue(text.contains("${TextPadding.padLeftSide("${totals.cashAmount.toLong()}", 9)}\n"))
    assertTrue(text.contains("${TextPadding.padLeftSide("${totals.quantity.toLong()}", 15)} karton"))
  }

  @Test
  fun `the list is titled as a settlement list and carries the print time`() {
    val text = PrintEndErrandTextBuilder.build(settlement(settlementRound(17, isInProgress = false)), printedAt)

    assertTrue(text.contains("{b}KÖRELSZÁMOLÓ LISTA | 2026.12.17.{/b}"))
    assertTrue(text.contains("Nyomtatva: 2026.12.17. 14:32"))
  }

  @Test
  fun `a round in progress is marked Folyamatban and a finished one Lezárva`() {
    val running = PrintEndErrandTextBuilder.build(settlement(settlementRound(17, isInProgress = true)), printedAt)
    val closed = PrintEndErrandTextBuilder.build(settlement(settlementRound(17, isInProgress = false)), printedAt)

    assertTrue(running.contains("Állapot  : Folyamatban"))
    assertFalse(running.contains("Lezárva"))
    assertTrue(closed.contains("Állapot  : Lezárva"))
  }

  @Test
  fun `a single round has no day totals`() {
    val round = settlementRound(17, isInProgress = true, buildRoundReceipt(1))

    val text = PrintEndErrandTextBuilder.build(settlement(round), printedAt)

    assertFalse(text.contains("Nap összesen"))
  }

  @Test
  fun `several rounds print a section each and the day totals once`() {
    val earlier =
      settlementRound(
        17,
        false,
        buildRoundReceipt(1, roundedAmount = 400.0, quantity = 1.0),
        buildRoundReceipt(2, roundedAmount = 600.0, paymentDays = 8, quantity = 2.0),
      )
    val current = settlementRound(18, true, buildRoundReceipt(3, roundedAmount = 300.0, quantity = 4.0))

    val text = PrintEndErrandTextBuilder.build(settlement(current, earlier), printedAt)

    assertEquals(2, Regex("Állapot  : ").findAll(text).count())
    assertTrue(text.indexOf("Kör      : 17 ") < text.indexOf("Kör      : 18 "))
    assertTrue(text.contains("Nap      : 2026.01.05 (2 kör)"))
    assertTrue(text.contains(totalsLine("Összesen (2 db számla)", 1000)))
    assertTrue(text.contains(totalsLine("Összesen (1 db számla)", 300)))
    assertTrue(text.contains(totalsLine("Nap összesen (3 db számla)", 1300)))
    assertTrue(text.contains(totalsLine("Nap készpénzes számlák összesen", 700)))
    assertEquals(1, Regex("A számlákat és a készpénzt:").findAll(text).count())
    assertTrue(
      text.contains(
        "Számlázott készlet összesen: ${TextPadding.padLeftSide("7", 15)} karton, " +
          "${TextPadding.padLeftSide("1300", 11)} Ft",
      ),
    )
  }

  @Test
  fun `a canceled receipt of an earlier round counts as two in the day totals and adds no money`() {
    val earlier =
      settlementRound(
        17,
        false,
        buildRoundReceipt(5, cancelSerialNumber = 6, cancelYearCode = 26, roundedAmount = 700.0),
      )
    val current = settlementRound(18, true, buildRoundReceipt(7, roundedAmount = 200.0))

    val text = PrintEndErrandTextBuilder.build(settlement(earlier, current), printedAt)

    assertTrue(text.contains(totalsLine("Nap összesen (3 db számla)", 200)))
  }

  @Test
  fun `no line of a one-round or a day list is wider than the separator lines`() {
    val earlier =
      settlementRound(
        17,
        false,
        buildRoundReceipt(1, buyerName = "Nagyon Hosszú Partner Cégnév Kft. Bt.", roundedAmount = 123456.0),
      )
    val current = settlementRound(18, true, buildRoundReceipt(3, roundedAmount = 300.0))

    val texts =
      listOf(
        PrintEndErrandTextBuilder.build(settlement(current), printedAt),
        PrintEndErrandTextBuilder.build(settlement(earlier, current), printedAt),
      )

    texts.forEach { text ->
      val widest = text.lines().maxOf { it.replace("{b}", "").replace("{/b}", "").length }
      assertEquals(67, widest)
    }
  }
}
