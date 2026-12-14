package com.zephyr.boreal.api.dto.response

import kotlinx.serialization.Serializable

/** The envelope the device endpoints wrap their answer in. */
@Serializable
data class DataEnvelopeDto<T>(
  val data: T,
)

@Serializable
data class ActivationRequestedDto(
  val requestId: Int,
  val fingerprint: String,
)

@Serializable
data class NonceDto(
  val nonce: String,
  val expiresIn: Int,
)

@Serializable
data class SecretSetDto(
  val kind: String,
)

/** A one-time permission for the one operation it was asked for. */
@Serializable
data class StepUpGrantDto(
  val grant: String,
  val expiresIn: Int,
)

/** What the server says when it refuses: [reason] is what the app routes on. */
@Serializable
data class ApiErrorDto(
  val message: String? = null,
  val reason: String? = null,
  val attemptsLeft: Int? = null,
  // Seconds before the next entry is accepted
  val retryAfter: Int? = null,
)
