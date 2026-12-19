package com.zephyr.boreal.data.repository

import com.zephyr.boreal.api.ReceiptApiService
import com.zephyr.boreal.api.dto.request.CreateCancelReceiptDataDto
import com.zephyr.boreal.api.dto.request.CreateCancelReceiptsRequestDto
import com.zephyr.boreal.api.dto.request.CreateReceiptRequestDataDto
import com.zephyr.boreal.api.dto.request.CreateReceiptsRequestDto
import com.zephyr.boreal.api.dto.response.ReceiptBuyerDto
import com.zephyr.boreal.api.dto.response.ReceiptResponseDataDto
import com.zephyr.boreal.api.dto.response.ReceiptVatAmountDto
import com.zephyr.boreal.api.dto.response.ReceiptVendorDto
import com.zephyr.boreal.api.dto.response.ReceiptsResponseDto
import com.zephyr.boreal.data.local.dao.CacheMetadataDao
import com.zephyr.boreal.domain.model.PartnerType
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.user.UserSessionStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ReceiptsRepositoryTest {
  private val apiService: ReceiptApiService = mock()
  private val cacheMetadataDao: CacheMetadataDao = mock()
  private val connectivityObserver: ConnectivityObserver = mock()
  private val userSessionStore: UserSessionStore = mock()

  private fun createRepository() =
    ReceiptsRepository(apiService, cacheMetadataDao, connectivityObserver, userSessionStore)

  private val vendor = ReceiptVendorDto("V", "HU", "1000", "Bp", "Addr", "FELIR0001", "iban", "acc", "vat")
  private val buyer =
    ReceiptBuyerDto(1, "B", "HU", "1000", "Bp", "Addr", "B", "HU", "1000", "Bp", "Addr", type = PartnerType.COMPANY)
  private val vatAmounts = listOf(ReceiptVatAmountDto("27", 100.0, 27.0, 127.0))

  private fun buildRequest(serialNumber: Int = 100) =
    CreateReceiptRequestDataDto(
      partnerId = 1,
      partnerCode = "P00001",
      partnerSiteCode = "S001",
      idempotencyKey = KEY,
      serialNumber = serialNumber,
      yearCode = 26,
      vendor = vendor,
      buyer = buyer,
      invoiceDate = "2026-07-18",
      fulfillmentDate = "2026-07-18",
      paymentDays = 0,
      paidDate = "2026-07-18",
      items = emptyList(),
      otherItems = emptyList(),
      quantity = 1.0,
      netAmount = 100.0,
      vatAmount = 27.0,
      grossAmount = 127.0,
      vatAmounts = vatAmounts,
      roundAmount = 0.0,
      roundedAmount = 127.0,
    )

  private fun buildResponseData(serialNumber: Int) =
    ReceiptResponseDataDto(
      id = 1,
      companyId = 1,
      companyCode = "C",
      partnerId = 1,
      partnerCode = "P00001",
      partnerSiteCode = "S001",
      serialNumber = serialNumber,
      yearCode = 26,
      vendor = vendor,
      buyer = buyer,
      invoiceDate = "2026-07-18",
      fulfillmentDate = "2026-07-18",
      paidDate = "2026-07-18",
      items = emptyList(),
      otherItems = emptyList(),
      quantity = 1.0,
      netAmount = 100.0,
      vatAmount = 27.0,
      grossAmount = 127.0,
      vatAmounts = vatAmounts,
      roundAmount = 0.0,
      roundedAmount = 127.0,
      createdAt = "2026-07-18T00:00:00Z",
      updatedAt = "2026-07-18T00:00:00Z",
    )

  @Test
  fun `createReceipt returns success on the first attempt when the backend creates a receipt`() =
    runTest {
      whenever(apiService.createReceipt(any())).thenReturn(ReceiptsResponseDto(listOf(buildResponseData(100))))

      val result = createRepository().createReceipt(buildRequest(serialNumber = 100))

      assertTrue(result is SaleResult.Created)
      verify(apiService, times(1)).createReceipt(any())
    }

  @Test
  fun `createReceipt retries with the next serial number when the backend returns an empty list`() =
    runTest {
      whenever(apiService.createReceipt(any()))
        .thenReturn(ReceiptsResponseDto(emptyList()))
        .thenReturn(ReceiptsResponseDto(listOf(buildResponseData(101))))

      val result = createRepository().createReceipt(buildRequest(serialNumber = 100))

      assertTrue(result is SaleResult.Created)
      val captor = argumentCaptor<CreateReceiptsRequestDto>()
      verify(apiService, times(2)).createReceipt(captor.capture())
      assertEquals(
        100,
        captor.firstValue.data
          .first()
          .serialNumber,
      )
      assertEquals(
        101,
        captor.secondValue.data
          .first()
          .serialNumber,
      )
    }

  @Test
  fun `cancelReceipt retries with the next serial number when the one it sent is taken`() =
    runTest {
      whenever(apiService.cancelReceipt(any()))
        .thenReturn(ReceiptsResponseDto(emptyList()))
        .thenReturn(ReceiptsResponseDto(listOf(buildResponseData(100))))

      val result =
        createRepository().cancelReceipt(
          CreateCancelReceiptDataDto(id = 1, cancelSerialNumber = 101, cancelYearCode = 26),
        )

      assertTrue(result is ApiResource.Success)
      val captor = argumentCaptor<CreateCancelReceiptsRequestDto>()
      verify(apiService, times(2)).cancelReceipt(captor.capture())
      assertEquals(listOf(101, 102), captor.allValues.map { it.data.single().cancelSerialNumber })
    }

  @Test
  fun `createReceipt gives up after exhausting retries and returns an error instead of crashing`() =
    runTest {
      whenever(apiService.createReceipt(any())).thenReturn(ReceiptsResponseDto(emptyList()))

      val result = createRepository().createReceipt(buildRequest(serialNumber = 100))

      assertTrue(result is SaleResult.Rejected)
      verify(apiService, times(5)).createReceipt(any())
    }

  @Test
  fun `createReceipt keeps the key of the sale on every attempt, also after a serial number bump`() =
    runTest {
      whenever(apiService.createReceipt(any()))
        .thenReturn(ReceiptsResponseDto(emptyList()))
        .thenReturn(ReceiptsResponseDto(listOf(buildResponseData(101))))

      createRepository().createReceipt(buildRequest(serialNumber = 100))

      val captor = argumentCaptor<CreateReceiptsRequestDto>()
      verify(apiService, times(2)).createReceipt(captor.capture())
      assertEquals(listOf(KEY, KEY), captor.allValues.map { it.data.first().idempotencyKey })
    }

  @Test
  fun `createReceipt returns the receipt the server answers with, whatever serial number it carries`() =
    runTest {
      whenever(apiService.createReceipt(any())).thenReturn(ReceiptsResponseDto(listOf(buildResponseData(101))))

      val result = createRepository().createReceipt(buildRequest(serialNumber = 100))

      assertEquals(101, (result as SaleResult.Created).receipt.serialNumber)
    }

  @Test
  fun `createReceipt reports an outcome that is not known when the api call fails without an answer`() =
    runTest {
      whenever(apiService.createReceipt(any())).thenThrow(RuntimeException("boom"))

      val result = createRepository().createReceipt(buildRequest())

      assertTrue(result is SaleResult.Unknown)
      verify(apiService, times(1)).createReceipt(any())
    }

  @Test
  fun `createReceipt reports an outcome that is not known when the connection breaks`() =
    runTest {
      whenever(apiService.createReceipt(any())).thenAnswer { throw IOException("timeout") }

      assertTrue(createRepository().createReceipt(buildRequest()) is SaleResult.Unknown)
    }

  @ParameterizedTest
  @ValueSource(ints = [401, 403, 404, 422])
  fun `createReceipt reports a refusal when the server did nothing`(code: Int) =
    runTest {
      whenever(apiService.createReceipt(any())).thenAnswer { throw httpError(code) }

      assertTrue(createRepository().createReceipt(buildRequest()) is SaleResult.Rejected)
      verify(apiService, times(1)).createReceipt(any())
    }

  @ParameterizedTest
  @ValueSource(ints = [400, 500, 502, 503])
  fun `createReceipt reports an outcome that is not known when the answer can hide a booked sale`(code: Int) =
    runTest {
      whenever(apiService.createReceipt(any())).thenAnswer { throw httpError(code) }

      assertTrue(createRepository().createReceipt(buildRequest()) is SaleResult.Unknown)
    }

  private fun httpError(code: Int) =
    HttpException(Response.error<Any>(code, "{}".toResponseBody("application/json".toMediaType())))

  private companion object {
    const val KEY = "5d6e3a0e-4a38-4d2f-9a53-1b2c3d4e5f60"
  }
}
