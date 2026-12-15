package com.zephyr.boreal.api.dto.response

import com.zephyr.boreal.domain.model.StockDay
import kotlinx.serialization.Serializable

@Serializable
data class StockDayResponseDto(
  val data: StockDay,
)
