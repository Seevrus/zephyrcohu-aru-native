package com.zephyr.boreal.api

import com.zephyr.boreal.api.dto.response.ApiErrorDto
import kotlinx.serialization.json.Json
import okhttp3.Response
import retrofit2.HttpException

private const val PEEKED_BYTES = 4096L

/** What the server said when it refused, if it said anything readable. */
fun HttpException.apiError(json: Json): ApiErrorDto? =
  runCatching {
    response()?.errorBody()?.string()?.let { json.decodeFromString<ApiErrorDto>(it) }
  }.getOrNull()

/** As above for a raw response, leaving its body to be read later. */
fun Response.apiError(json: Json): ApiErrorDto? =
  runCatching { json.decodeFromString<ApiErrorDto>(peekBody(PEEKED_BYTES).string()) }.getOrNull()
