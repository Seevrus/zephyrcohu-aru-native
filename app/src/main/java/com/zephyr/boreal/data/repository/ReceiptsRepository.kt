package com.zephyr.boreal.data.repository

import android.util.Log
import com.zephyr.boreal.api.ReceiptApiService
import com.zephyr.boreal.api.dto.request.CreateCancelReceiptDataDto
import com.zephyr.boreal.api.dto.request.CreateCancelReceiptsRequestDto
import com.zephyr.boreal.api.dto.request.CreateOrdersRequestDto
import com.zephyr.boreal.api.dto.request.CreateReceiptRequestDataDto
import com.zephyr.boreal.api.dto.request.CreateReceiptsRequestDto
import com.zephyr.boreal.api.dto.request.OrderRequestDataDto
import com.zephyr.boreal.data.local.dao.CacheMetadataDao
import com.zephyr.boreal.data.mapper.toDomain
import com.zephyr.boreal.domain.model.CreatedOrder
import com.zephyr.boreal.domain.model.Receipt
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.user.UserSessionStore
import retrofit2.HttpException
import java.net.HttpURLConnection
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "ReceiptsRepository"
private const val MAX_SERIAL_NUMBER_RETRIES = 5
private const val HTTP_UNPROCESSABLE_ENTITY = 422
private val REFUSAL_STATUS_CODES =
  setOf(
    HttpURLConnection.HTTP_UNAUTHORIZED,
    HttpURLConnection.HTTP_FORBIDDEN,
    HttpURLConnection.HTTP_NOT_FOUND,
    HTTP_UNPROCESSABLE_ENTITY,
  )

@Singleton
class ReceiptsRepository
  @Inject
  constructor(
    private val apiService: ReceiptApiService,
    cacheMetadataDao: CacheMetadataDao,
    connectivityObserver: ConnectivityObserver,
    userSessionStore: UserSessionStore,
  ) : BaseRepository(connectivityObserver, userSessionStore, cacheMetadataDao) {
    /**
     * Every attempt carries the key of the sale, so the backend answers a repeat of a sale it has
     * booked with that receipt, whatever serial number the repeat comes with.
     *
     * An empty `data` array with a 200 status therefore means the backend booked nothing: another
     * sale or storno holds the serial number. That happens when the locally cached receipt list is stale (e.g.
     * after a reinstall) and recomputes a number the server has already used. Retry with the next
     * serial number until the server accepts one.
     *
     * A failure is [SaleResult.Rejected] only when the server did nothing. Anything else may hide a
     * booked sale, so the caller keeps the sale as it is and sends it again with its key.
     */
    @Suppress("ReturnCount")
    suspend fun createReceipt(request: CreateReceiptRequestDataDto): SaleResult {
      var currentRequest = request
      repeat(MAX_SERIAL_NUMBER_RETRIES) {
        try {
          val response = apiService.createReceipt(CreateReceiptsRequestDto(listOf(currentRequest)))
          val created = response.data.firstOrNull()
          if (created != null) {
            return SaleResult.Created(created.toDomain())
          }
          currentRequest = currentRequest.copy(serialNumber = currentRequest.serialNumber + 1)
        } catch (e: Exception) {
          Log.e(TAG, "createReceipt failed", e)
          return failedSale(e)
        }
      }
      return SaleResult.Rejected("A számla sorszáma többszöri próbálkozás után is foglalt.")
    }

    /**
     * 401, 403, 404 and 422 are answered before the sale is looked at. The endpoint turns every
     * other exception, also one after the commit, into 400, so 400 settles nothing, like a 5xx or
     * a connection that broke.
     */
    private fun failedSale(e: Exception): SaleResult {
      val message = e.localizedMessage ?: "Failed to create receipt"
      val isRefusal = e is HttpException && e.code() in REFUSAL_STATUS_CODES
      return if (isRefusal) SaleResult.Rejected(message) else SaleResult.Unknown(message)
    }

    /** Like a sale, a storno whose serial number is taken is left out of the answer: try the next one. */
    suspend fun cancelReceipt(request: CreateCancelReceiptDataDto): ApiResource<Receipt> =
      try {
        val cancelled =
          (0 until MAX_SERIAL_NUMBER_RETRIES).firstNotNullOfOrNull { bump ->
            val attempt = request.copy(cancelSerialNumber = request.cancelSerialNumber + bump)
            apiService.cancelReceipt(CreateCancelReceiptsRequestDto(listOf(attempt))).data.firstOrNull()
          }
        if (cancelled != null) {
          ApiResource.Success(cancelled.toDomain())
        } else {
          ApiResource.Error("A számla nem található, vagy nincs szabad sorszám a sztornóhoz.")
        }
      } catch (e: Exception) {
        Log.e(TAG, "cancelReceipt failed", e)
        ApiResource.Error(e.localizedMessage ?: "Failed to cancel receipt")
      }

    suspend fun createOrders(request: List<OrderRequestDataDto>): ApiResource<List<CreatedOrder>> =
      try {
        val response = apiService.createOrders(CreateOrdersRequestDto(request))
        ApiResource.Success(response.data.map { it.toDomain() })
      } catch (e: Exception) {
        Log.e(TAG, "createOrders failed", e)
        ApiResource.Error(e.localizedMessage ?: "Failed to create orders")
      }
  }
