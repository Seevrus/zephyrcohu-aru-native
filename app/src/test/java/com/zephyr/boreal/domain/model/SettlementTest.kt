package com.zephyr.boreal.domain.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SettlementTest {
  private fun round(id: Int) =
    Round(
      id = id,
      user = RoundUser(id = 1, userName = "user1", name = "Kovács Béla"),
      store = RoundStore(id = 2, code = "K1", name = "Kamion 1"),
      partnerList = RoundPartnerList(id = 3, name = "Északi kör"),
      yearCode = 2026,
      roundStarted = "2026-01-05",
      roundFinished = null,
      lastSerialNumber = 50,
    )

  private fun receipt(
    serialNumber: Int,
    amount: Double = 1000.0,
    quantity: Double = 1.0,
    paymentDays: Int = 0,
    cancelSerialNumber: Int? = null,
  ) = SettlementReceipt(
    serialNumber = serialNumber,
    yearCode = 26,
    cancelSerialNumber = cancelSerialNumber,
    cancelYearCode = cancelSerialNumber?.let { 26 },
    buyerName = "Partner Ltd.",
    buyerVatNumber = null,
    roundedAmount = amount,
    quantity = quantity,
    paymentDays = paymentDays,
    isCanceled = cancelSerialNumber != null,
  )

  private fun settlementRound(
    id: Int,
    vararg receipts: SettlementReceipt,
  ) = SettlementRound(round(id), receipts.toList(), isInProgress = false)

  @Test
  fun `a round's totals add up the standing invoices`() {
    val totals =
      settlementRound(
        1,
        receipt(1, amount = 1000.0, quantity = 2.0),
        receipt(2, amount = 500.0, quantity = 1.0, paymentDays = 8),
      ).totals

    assertEquals(SettlementTotals(quantity = 3.0, amount = 1500.0, cashAmount = 1000.0, numberOfReceipts = 2), totals)
  }

  @Test
  fun `a cancelled invoice counts as two invoices and adds no amount or quantity`() {
    val totals =
      settlementRound(
        1,
        receipt(1, amount = 1000.0, quantity = 2.0),
        receipt(2, amount = 700.0, quantity = 4.0, cancelSerialNumber = 3),
      ).totals

    assertEquals(SettlementTotals(quantity = 2.0, amount = 1000.0, cashAmount = 1000.0, numberOfReceipts = 3), totals)
  }

  @Test
  fun `a round without invoices has empty totals`() {
    assertEquals(SettlementTotals(0.0, 0.0, 0.0, 0), settlementRound(1).totals)
  }

  @Test
  fun `the day totals add up all the rounds`() {
    val settlement =
      Settlement(
        userName = "user1",
        name = "Kovács Béla",
        rounds =
          listOf(
            settlementRound(1, receipt(1, amount = 1000.0, quantity = 2.0)),
            settlementRound(2, receipt(2, amount = 300.0, quantity = 1.0, paymentDays = 8, cancelSerialNumber = 4)),
            settlementRound(3, receipt(5, amount = 200.0, quantity = 1.0)),
          ),
      )

    assertEquals(
      SettlementTotals(quantity = 3.0, amount = 1200.0, cashAmount = 1200.0, numberOfReceipts = 4),
      settlement.dayTotals,
    )
  }

  @Test
  fun `a server receipt keeps its year code and the year code of its cancellation`() {
    val converted =
      RoundReceipt(
        id = 1,
        serialNumber = 12,
        yearCode = 26,
        cancelSerialNumber = 14,
        cancelYearCode = 27,
        paymentDays = 0,
        buyer = RoundReceiptBuyer(name = "Partner Ltd.", vatNumber = null),
        quantity = 1.0,
        netAmount = 1000.0,
        vatAmount = 270.0,
        grossAmount = 1270.0,
        roundAmount = 0.0,
        roundedAmount = 1270.0,
      ).toSettlementReceipt()

    assertEquals(26, converted.yearCode)
    assertEquals(27, converted.cancelYearCode)
  }

  @Test
  fun `the rounds are listed oldest first and the invoices by serial number`() {
    val settlement =
      Settlement(
        userName = "user1",
        name = "Kovács Béla",
        rounds = listOf(settlementRound(9, receipt(10), receipt(9)), settlementRound(2)),
      )

    assertEquals(listOf(2, 9), settlement.sortedRounds.map { it.round.id })
    assertEquals(
      listOf(9, 10),
      settlement.sortedRounds
        .last()
        .sortedReceipts
        .map { it.serialNumber },
    )
  }
}
