package com.zephyr.boreal.api

import com.zephyr.boreal.api.dto.request.FinishRoundRequestDto
import com.zephyr.boreal.api.dto.request.StartRoundRequestDto
import com.zephyr.boreal.api.dto.response.RoundResponseDto
import com.zephyr.boreal.api.dto.response.RoundsResponseDto
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query

interface RoundApiService {
  /** [scope] is whose rounds (`user` or `company`); [date] (`yyyy-MM-dd`) narrows them to one day, uncapped. */
  @GET("rounds")
  suspend fun getRounds(
    @Query("scope") scope: String,
    @Query("date") date: String? = null,
  ): RoundsResponseDto

  @POST("rounds/start")
  suspend fun startRound(
    @Body request: StartRoundRequestDto,
    @Header("X-Step-Up") stepUpGrant: String,
  ): RoundResponseDto

  @POST("rounds/finish")
  suspend fun finishRound(
    @Body request: FinishRoundRequestDto,
  ): RoundResponseDto
}
