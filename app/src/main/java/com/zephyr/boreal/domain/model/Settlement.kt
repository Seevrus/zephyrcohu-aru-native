package com.zephyr.boreal.domain.model

/**
 * One invoice line of the settlement list ("Körelszámoló lista"), whether it comes from the
 * phone's own receipts (a running round) or from a finished round the server returned.
 */
data class SettlementReceipt(
  val serialNumber: Int,
  val cancelSerialNumber: Int?,
  val buyerName: String,
  val buyerVatNumber: String?,
  val roundedAmount: Double,
  val quantity: Double,
  val paymentDays: Int,
  val isCanceled: Boolean,
)

/** A round of the list; [isInProgress] is the status printed next to it. */
data class SettlementRound(
  val round: Round,
  val receipts: List<SettlementReceipt>,
  val isInProgress: Boolean,
)

/** The rounds of one day of one driver, oldest first. A list of several rounds ends in day totals. */
data class Settlement(
  val userName: String,
  val name: String,
  val rounds: List<SettlementRound>,
)

fun Receipt.toSettlementReceipt() =
  SettlementReceipt(
    serialNumber = serialNumber,
    cancelSerialNumber = cancelSerialNumber,
    buyerName = buyer.name,
    buyerVatNumber = buyer.vatNumber,
    roundedAmount = roundedAmount,
    quantity = quantity,
    paymentDays = paymentDays,
    isCanceled = isCanceled,
  )

fun RoundReceipt.toSettlementReceipt() =
  SettlementReceipt(
    serialNumber = serialNumber,
    cancelSerialNumber = cancelSerialNumber,
    buyerName = buyer.name,
    buyerVatNumber = buyer.vatNumber,
    roundedAmount = roundedAmount,
    quantity = quantity,
    paymentDays = paymentDays,
    isCanceled = cancelSerialNumber != null && cancelYearCode != null,
  )

/** Which rounds a settlement list covers: the current round only, or the whole day of that round. */
enum class SettlementScope { ROUND, DAY }

/** The day a round belongs to, as `yyyy-MM-dd`: the day it started, whenever it finishes. */
val Round.day: String
  get() = roundStarted.take("yyyy-MM-dd".length)
