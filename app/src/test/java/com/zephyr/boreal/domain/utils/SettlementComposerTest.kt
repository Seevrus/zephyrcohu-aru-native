package com.zephyr.boreal.domain.utils

import com.zephyr.boreal.domain.model.Round
import com.zephyr.boreal.domain.model.RoundPartnerList
import com.zephyr.boreal.domain.model.RoundReceipt
import com.zephyr.boreal.domain.model.RoundReceiptBuyer
import com.zephyr.boreal.domain.model.RoundStore
import com.zephyr.boreal.domain.model.RoundUser
import com.zephyr.boreal.domain.model.SettlementScope
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SettlementComposerTest {
  private fun round(
    id: Int,
    finished: Boolean = true,
    receipts: List<RoundReceipt> = emptyList(),
  ) = Round(
    id = id,
    user = RoundUser(id = 1, userName = "user1", name = "Kovács Béla"),
    store = RoundStore(id = 2, code = "K1", name = "Kamion 1"),
    partnerList = RoundPartnerList(id = 3, name = "Északi kör"),
    yearCode = 2026,
    roundStarted = "2026-12-10",
    roundFinished = if (finished) "2026-12-10" else null,
    lastSerialNumber = null,
    receipts = receipts,
  )

  private fun receipt(serialNumber: Int) =
    RoundReceipt(
      id = serialNumber,
      serialNumber = serialNumber,
      yearCode = 26,
      cancelSerialNumber = null,
      cancelYearCode = null,
      paymentDays = 0,
      buyer = RoundReceiptBuyer("Partner Ltd.", null),
      quantity = 1.0,
      netAmount = 100.0,
      vatAmount = 0.0,
      grossAmount = 100.0,
      roundAmount = 0.0,
      roundedAmount = 100.0,
    )

  private val current = round(18, finished = false)

  @Test
  fun `the round scope is the current round alone, however many rounds the day has`() {
    val settlement =
      SettlementComposer.compose(
        scope = SettlementScope.ROUND,
        userName = "user1",
        name = "Kovács Béla",
        round = current,
        receipts = emptyList(),
        isInProgress = true,
        cachedDayRounds = listOf(round(17)),
      )

    assertEquals(listOf(18), settlement.rounds.map { it.round.id })
    assertTrue(settlement.rounds.single().isInProgress)
  }

  @Test
  fun `the day scope adds the finished rounds of the day, oldest first`() {
    val settlement =
      SettlementComposer.compose(
        scope = SettlementScope.DAY,
        userName = "user1",
        name = "Kovács Béla",
        round = current,
        receipts = emptyList(),
        isInProgress = true,
        cachedDayRounds = listOf(round(17, receipts = listOf(receipt(5))), round(16)),
      )

    assertEquals(listOf(16, 17, 18), settlement.rounds.map { it.round.id })
    assertEquals(listOf(false, false, true), settlement.rounds.map { it.isInProgress })
    assertEquals(listOf(5), settlement.rounds[1].receipts.map { it.serialNumber })
  }

  @Test
  fun `without the phone's receipts the last round comes from the cache like the others`() {
    val last = round(18, receipts = listOf(receipt(9)))

    val settlement =
      SettlementComposer.compose(
        scope = SettlementScope.DAY,
        userName = "user1",
        name = "Kovács Béla",
        round = round(18),
        receipts = null,
        isInProgress = false,
        cachedDayRounds = listOf(last, round(17)),
      )

    assertEquals(listOf(17, 18), settlement.rounds.map { it.round.id })
    assertEquals(
      listOf(9),
      settlement.rounds
        .last()
        .receipts
        .map { it.serialNumber },
    )
    assertFalse(settlement.rounds.last().isInProgress)
  }

  @Test
  fun `without the phone's receipts and a cache, the round the user has is listed on its own`() {
    val settlement =
      SettlementComposer.compose(
        scope = SettlementScope.ROUND,
        userName = "user1",
        name = "Kovács Béla",
        round = round(18, receipts = listOf(receipt(4))),
        receipts = null,
        isInProgress = false,
        cachedDayRounds = emptyList(),
      )

    assertEquals(
      listOf(4),
      settlement.rounds
        .single()
        .receipts
        .map { it.serialNumber },
    )
  }

  @Test
  fun `the current round is never taken from the cache, which may already hold its server copy`() {
    val closing = round(18, finished = true, receipts = listOf(receipt(9)))

    val settlement =
      SettlementComposer.compose(
        scope = SettlementScope.DAY,
        userName = "user1",
        name = "Kovács Béla",
        round = round(18, finished = true),
        receipts = emptyList(),
        isInProgress = false,
        cachedDayRounds = listOf(closing, round(17)),
      )

    assertEquals(listOf(17, 18), settlement.rounds.map { it.round.id })
    assertTrue(
      settlement.rounds
        .last()
        .receipts
        .isEmpty(),
    )
    assertFalse(settlement.rounds.last().isInProgress)
  }
}
