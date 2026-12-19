package com.zephyr.boreal.data.repository

import com.zephyr.boreal.domain.model.Receipt

sealed interface SaleResult {
  /** The server has the sale. [receipt] is the booked one, also when this send was a repeat. */
  data class Created(
    val receipt: Receipt,
  ) : SaleResult

  /** The server did not book the sale: it can be changed or dropped. */
  data class Rejected(
    val message: String,
  ) : SaleResult

  /** The sale may or may not have been booked. Only the same sale, with the same key, may be sent again. */
  data class Unknown(
    val message: String,
  ) : SaleResult
}
