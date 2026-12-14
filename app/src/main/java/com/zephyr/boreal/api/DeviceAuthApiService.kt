package com.zephyr.boreal.api

import com.zephyr.boreal.api.dto.request.ActivateDeviceRequestDto
import com.zephyr.boreal.api.dto.request.ActivationRequestDto
import com.zephyr.boreal.api.dto.request.RefreshRequestDto
import com.zephyr.boreal.api.dto.request.SetSecretRequestDto
import com.zephyr.boreal.api.dto.request.StepUpRequestDto
import com.zephyr.boreal.api.dto.request.UnlockEventsRequestDto
import com.zephyr.boreal.api.dto.request.UnlockRequestDto
import com.zephyr.boreal.api.dto.response.ActivationRequestedDto
import com.zephyr.boreal.api.dto.response.DataEnvelopeDto
import com.zephyr.boreal.api.dto.response.LoginResponseDto
import com.zephyr.boreal.api.dto.response.NonceDto
import com.zephyr.boreal.api.dto.response.SecretSetDto
import com.zephyr.boreal.api.dto.response.StepUpGrantDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

/** Pairing this phone with its user, its secret and its sessions. */
interface DeviceAuthApiService {
  @POST("devices/activation-requests")
  suspend fun requestActivation(
    @Body request: ActivationRequestDto,
  ): DataEnvelopeDto<ActivationRequestedDto>

  @POST("devices/activate")
  suspend fun activate(
    @Body request: ActivateDeviceRequestDto,
  ): DataEnvelopeDto<LoginResponseDto>

  @POST("auth/nonce")
  suspend fun nonce(): DataEnvelopeDto<NonceDto>

  @POST("auth/secret")
  suspend fun setSecret(
    @Body request: SetSecretRequestDto,
  ): DataEnvelopeDto<SecretSetDto>

  @POST("auth/unlock")
  suspend fun unlock(
    @Body request: UnlockRequestDto,
  ): DataEnvelopeDto<LoginResponseDto>

  @POST("auth/refresh")
  suspend fun refresh(
    @Body request: RefreshRequestDto,
  ): DataEnvelopeDto<LoginResponseDto>

  @POST("auth/step-up")
  suspend fun stepUp(
    @Body request: StepUpRequestDto,
  ): DataEnvelopeDto<StepUpGrantDto>

  @POST("auth/unlock-events")
  suspend fun unlockEvents(
    @Body request: UnlockEventsRequestDto,
  ): Response<Unit>
}
