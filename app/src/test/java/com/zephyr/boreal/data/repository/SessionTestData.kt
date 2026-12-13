package com.zephyr.boreal.data.repository

import com.zephyr.boreal.api.dto.response.DataEnvelopeDto
import com.zephyr.boreal.api.dto.response.LoginResponseDto
import com.zephyr.boreal.api.dto.response.PartialCompanyDto
import com.zephyr.boreal.api.dto.response.TokenDto
import com.zephyr.boreal.domain.model.UserRole
import com.zephyr.boreal.domain.model.UserState
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response

fun sessionAnswer(token: String = "new-token") =
  DataEnvelopeDto(
    LoginResponseDto(
      id = 1,
      userName = "abc",
      state = UserState.IDLE,
      name = "Teszt Elek",
      isDev = false,
      roles = listOf(UserRole.APP),
      lastActive = "2026-12-13 08:00:00",
      createdAt = "2026-12-12T19:13:29.000000Z",
      updatedAt = "2026-12-12T19:13:29.000000Z",
      company = PartialCompanyDto(1, "Company"),
      token =
        TokenDto(
          tokenType = "Bearer",
          accessToken = token,
          abilities = listOf(UserRole.APP),
          expiresAt = "2026-12-14T08:00:00.000000Z",
        ),
    ),
  )

fun refusal(
  code: Int,
  reason: String? = null,
  extra: String = "",
): HttpException {
  val body = if (reason == null) "" else """{"message":"no","reason":"$reason"$extra}"""
  return HttpException(Response.error<Any>(code, body.toResponseBody("application/json".toMediaType())))
}
