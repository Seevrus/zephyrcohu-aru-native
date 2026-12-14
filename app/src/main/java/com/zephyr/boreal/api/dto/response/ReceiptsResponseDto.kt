package com.zephyr.boreal.api.dto.response

import com.zephyr.boreal.api.dto.request.OrderItemDto
import com.zephyr.boreal.domain.model.InvoiceType
import com.zephyr.boreal.domain.model.PartnerType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ReceiptVendorDto(
  val name: String,
  val country: String,
  val postalCode: String,
  val city: String,
  val address: String,
  val felir: String,
  val iban: String,
  val bankAccount: String,
  val vatNumber: String,
)

@Serializable
data class ReceiptBuyerDto(
  val id: Int,
  val name: String,
  val country: String,
  val postalCode: String,
  val city: String,
  val address: String,
  val deliveryName: String,
  val deliveryCountry: String,
  val deliveryPostalCode: String,
  val deliveryCity: String,
  val deliveryAddress: String,
  val iban: String? = null,
  val bankAccount: String? = null,
  val vatNumber: String? = null,
  // No default, so it is sent in the request too.
  val type: PartnerType,
)

@Serializable
data class ReceiptUserDto(
  val id: Int,
  val userName: String,
  val name: String,
  val phoneNumber: String,
)

/**
 * A finalized receipt line as returned by the API (ReceiptItemResource). Never carries an
 * expirationId — see [com.zephyr.boreal.api.dto.request.CreateReceiptItemDto] for the
 * request-side shape, which does.
 */
@Serializable
data class ReceiptItemDto(
  val id: Int,
  val articleNumber: String,
  val name: String,
  val quantity: Double,
  val unitName: String,
  val netPrice: Double,
  val netAmount: Double,
  val vatRate: String,
  val vatAmount: Double,
  val grossAmount: Double,
  val discountName: String? = null,
  @SerialName("CNCode")
  val cnCode: String,
  val expiresAt: String,
)

@Serializable
data class ReceiptOtherItemDto(
  val id: Int,
  val articleNumber: String,
  val name: String,
  val quantity: Double,
  val unitName: String,
  val netPrice: Double,
  val netAmount: Double,
  val vatRate: String,
  val vatAmount: Double,
  val grossAmount: Double,
  val comment: String? = null,
)

@Serializable
data class ReceiptVatAmountDto(
  val vatRate: String,
  val netAmount: Double,
  val vatAmount: Double,
  val grossAmount: Double,
)

@Serializable
data class ReceiptResponseDataDto(
  val id: Int,
  val companyId: Int,
  val companyCode: String,
  val partnerId: Int,
  // Null for an ad-hoc partner; the app's Json turns that into the default.
  val partnerCode: String = "",
  val partnerSiteCode: String = "",
  val serialNumber: Int,
  val yearCode: Int,
  val cancelSerialNumber: Int? = null,
  val cancelYearCode: Int? = null,
  val vendor: ReceiptVendorDto,
  val buyer: ReceiptBuyerDto,
  val invoiceDate: String,
  val fulfillmentDate: String,
  val invoiceType: InvoiceType,
  val paidDate: String,
  val user: ReceiptUserDto? = null,
  val items: List<ReceiptItemDto>,
  val otherItems: List<ReceiptOtherItemDto>? = null,
  val quantity: Double,
  val netAmount: Double,
  val vatAmount: Double,
  val grossAmount: Double,
  val vatAmounts: List<ReceiptVatAmountDto>,
  val roundAmount: Double,
  val roundedAmount: Double,
  val lastDownloadedAt: String? = null,
  val createdAt: String,
  val updatedAt: String,
)

@Serializable
data class CreatedOrderResponseDataDto(
  val id: Int,
  val partnerId: Int,
  // UTC
  val orderedAt: String,
  val items: List<OrderItemDto>,
)

@Serializable
data class CreateOrdersResponseDto(
  val data: List<CreatedOrderResponseDataDto>,
)

@Serializable
data class ReceiptsResponseDto(
  val data: List<ReceiptResponseDataDto>,
)
