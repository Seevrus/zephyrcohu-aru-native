package com.zephyr.boreal.api

import okhttp3.logging.HttpLoggingInterceptor

/** Values that would let whoever reads the log act as the user or the phone. */
private val SECRET_VALUES = Regex(""""(secret|oldSecret|accessToken|grant)"\s*:\s*"(?:\\.|[^"\\])*"""")

/** The activation code. A company's code is also called `code`, but is short and no secret. */
private val ACTIVATION_CODE = Regex(""""(code)"\s*:\s*"\d{8}"""")

private fun redact(message: String): String =
  listOf(SECRET_VALUES, ACTIVATION_CODE).fold(message) { text, pattern ->
    pattern.replace(text) { """"${it.groupValues[1]}":"***"""" }
  }

/** Logs requests and responses in full, with the sensitive values masked. */
fun redactingLoggingInterceptor(
  sink: HttpLoggingInterceptor.Logger = HttpLoggingInterceptor.Logger.DEFAULT,
): HttpLoggingInterceptor =
  HttpLoggingInterceptor { message -> sink.log(redact(message)) }.apply {
    level = HttpLoggingInterceptor.Level.BODY
    redactHeader("Authorization")
    redactHeader("X-Step-Up")
  }
