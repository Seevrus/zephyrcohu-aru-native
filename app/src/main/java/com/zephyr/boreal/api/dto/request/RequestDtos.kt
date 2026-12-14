package com.zephyr.boreal.api.dto.request

import kotlinx.serialization.Serializable

@Serializable
data class SelectStoreRequestDto(
  val data: SelectStoreDataDto,
)

@Serializable
data class SelectStoreDataDto(
  val storeId: Int,
)

@Serializable
data class StartRoundRequestDataDto(
  val storeId: Int,
  val partnerListId: Int,
  // yyyy-MM-dd
  val roundStarted: String,
)

@Serializable
data class StartRoundRequestDto(
  val data: StartRoundRequestDataDto,
)

@Serializable
data class CreateCancelReceiptDataDto(
  val id: Int,
  val cancelSerialNumber: Int,
  val cancelYearCode: Int,
)

@Serializable
data class CreateCancelReceiptsRequestDto(
  val data: List<CreateCancelReceiptDataDto>,
)

@Serializable
data class CreateReceiptsRequestDto(
  val data: List<CreateReceiptRequestDataDto>,
)

@Serializable
data class OrderRequestDataDto(
  val partnerId: Int,
  // UTC
  val orderedAt: String,
  val items: List<OrderItemDto>,
)

@Serializable
data class CreateOrdersRequestDto(
  val data: List<OrderRequestDataDto>,
)

@Serializable
data class FinishRoundRequestDto(
  val data: FinishRoundRequestDataDto,
)

@Serializable
data class SearchTaxNumberRequestDto(
  val data: SearchTaxNumberDataDto,
)

@Serializable
data class SearchTaxNumberDataDto(
  val taxNumber: String,
)

@Serializable
data class OrderItemDto(
  val articleNumber: String,
  val name: String,
  val quantity: Double,
)

@Serializable
data class ExpirationChangeDto(
  val expirationId: Int,
  val startingQuantity: Double,
  val quantityChange: Double,
  val finalQuantity: Double,
)

@Serializable
data class SaveSelectedItemsRequestDto(
  val data: SaveSelectedItemsRequestDataDto,
)

@Serializable
data class SaveSelectedItemsRequestDataDto(
  val changes: List<ExpirationChangeDto>,
  val idempotencyKey: String,
)

@Serializable
data class SellSelectedItemsRequestDto(
  val data: SellSelectedItemsRequestDataDto,
)

@Serializable
data class SellSelectedItemsRequestDataDto(
  val changes: List<ExpirationChangeDto>,
)

@Serializable
data class ActivationRequestDto(
  val userCode: String,
  val publicKey: String,
  val deviceModel: String,
  val appVersion: String,
)

@Serializable
data class ActivateDeviceRequestDto(
  val requestId: Int,
  val code: String,
  // Base64, DER, over "requestId:code"
  val signature: String,
)

@Serializable
data class SetSecretRequestDto(
  val nonce: String,
  // Base64, DER, over the nonce
  val nonceSignature: String,
  // "pin" or "pattern"
  val kind: String,
  val secret: String,
  // Only when changing the secret; left out of the first one
  val oldSecret: String? = null,
)

@Serializable
data class UnlockRequestDto(
  val deviceFingerprint: String,
  val nonce: String,
  val nonceSignature: String,
  val secret: String,
  val appVersion: String,
)

@Serializable
data class RefreshRequestDto(
  val deviceFingerprint: String,
  val nonce: String,
  val nonceSignature: String,
  val appVersion: String,
)

@Serializable
data class StepUpRequestDto(
  val nonce: String,
  val nonceSignature: String,
  val secret: String,
  // "start_round" or "start_loading"
  val purpose: String,
)

@Serializable
data class UnlockEventDto(
  val occurredAt: String,
)

@Serializable
data class UnlockEventsRequestDto(
  val events: List<UnlockEventDto>,
)
