package com.zephyr.boreal.domain.model

/**
 * One invoice line of the settlement list ("Körelszámoló lista"), whether it comes from the
 * phone's own receipts (a running round) or from a finished round the server returned.
 */
data class SettlementReceipt(
  val serialNumber: Int,
  val yearCode: Int,
  val cancelSerialNumber: Int?,
  val cancelYearCode: Int?,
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

/**
 * The figures a settlement list ends in. A cancelled invoice counts as two invoices (it and its
 * storno) and adds no amount or quantity.
 */
data class SettlementTotals(
  val quantity: Double,
  val amount: Double,
  val cashAmount: Double,
  val numberOfReceipts: Int,
)

/** The rounds of one day of one driver, oldest first. A list of several rounds ends in day totals. */
data class Settlement(
  val userName: String,
  val name: String,
  val rounds: List<SettlementRound>,
)

/** The invoices of the round by serial number. */
val SettlementRound.sortedReceipts: List<SettlementReceipt>
  get() = receipts.sortedBy { it.serialNumber }

/** The totals of the round's invoices. */
val SettlementRound.totals: SettlementTotals
  get() = receipts.totals()

/** The rounds, oldest first. */
val Settlement.sortedRounds: List<SettlementRound>
  get() = rounds.sortedBy { it.round.id }

/** The totals over every round of the list. */
val Settlement.dayTotals: SettlementTotals
  get() = rounds.flatMap { it.receipts }.totals()

private fun List<SettlementReceipt>.totals(): SettlementTotals =
  fold(SettlementTotals(0.0, 0.0, 0.0, 0)) { acc, receipt ->
    val numberOfReceipts = acc.numberOfReceipts + if (receipt.cancelSerialNumber == null) 1 else 2

    if (receipt.isCanceled) {
      acc.copy(numberOfReceipts = numberOfReceipts)
    } else {
      acc.copy(
        quantity = acc.quantity + receipt.quantity,
        amount = acc.amount + receipt.roundedAmount,
        cashAmount = acc.cashAmount + if (receipt.paymentDays > 0) 0.0 else receipt.roundedAmount,
        numberOfReceipts = numberOfReceipts,
      )
    }
  }

fun Receipt.toSettlementReceipt() =
  SettlementReceipt(
    serialNumber = serialNumber,
    yearCode = yearCode,
    cancelSerialNumber = cancelSerialNumber,
    cancelYearCode = cancelYearCode,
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
    yearCode = yearCode,
    cancelSerialNumber = cancelSerialNumber,
    cancelYearCode = cancelYearCode,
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
