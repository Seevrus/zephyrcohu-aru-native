package com.zephyr.boreal.domain.utils

import com.zephyr.boreal.domain.model.Receipt
import com.zephyr.boreal.domain.model.Round
import com.zephyr.boreal.domain.model.Settlement
import com.zephyr.boreal.domain.model.SettlementRound
import com.zephyr.boreal.domain.model.SettlementScope
import com.zephyr.boreal.domain.model.toSettlementReceipt

/**
 * Puts a settlement list together from the phone's own receipts of the current round and the
 * finished rounds of the day that were cached from the server.
 */
object SettlementComposer {
  /**
   * @param receipts the phone's own receipts of [round], or null when the phone no longer holds them
   *   (outside a round): then [round] is listed from the cached rounds, or as it is if they lack it
   * @param cachedDayRounds the finished rounds of the day. With [receipts] given, a round with the id
   *   of [round] is left out whatever it holds: the phone's own receipts are the truth for the current
   *   round, and the server copy of a round that was just closed would otherwise be counted twice.
   */
  fun compose(
    scope: SettlementScope,
    userName: String,
    name: String,
    round: Round,
    receipts: List<Receipt>?,
    isInProgress: Boolean,
    cachedDayRounds: List<Round>,
  ): Settlement {
    val current =
      if (receipts != null) {
        SettlementRound(round, receipts.map { it.toSettlementReceipt() }, isInProgress)
      } else {
        val stored = cachedDayRounds.find { it.id == round.id } ?: round
        SettlementRound(stored, stored.receipts.map { it.toSettlementReceipt() }, isInProgress)
      }

    val earlier =
      if (scope == SettlementScope.DAY) {
        cachedDayRounds
          .filter { it.id != round.id }
          .map {
            SettlementRound(
              it,
              it.receipts.map { receipt ->
                receipt.toSettlementReceipt()
              },
              isInProgress = false,
            )
          }
      } else {
        emptyList()
      }

    return Settlement(userName, name, (earlier + current).sortedBy { it.round.id })
  }
}
