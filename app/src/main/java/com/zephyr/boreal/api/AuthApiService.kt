package com.zephyr.boreal.api

import com.zephyr.boreal.api.dto.response.CheckTokenResponseDto
import retrofit2.http.GET

interface AuthApiService {
  @GET("users/check-token")
  suspend fun checkToken(): CheckTokenResponseDto
}
