package com.zephyr.boreal.data.repository

import com.zephyr.boreal.api.ItemApiService
import com.zephyr.boreal.api.dto.request.SaveSelectedItemsRequestDataDto
import com.zephyr.boreal.api.dto.request.SaveSelectedItemsRequestDto
import com.zephyr.boreal.domain.model.LoadConflictLine
import com.zephyr.boreal.domain.model.LoadStoreRole
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import retrofit2.HttpException
import retrofit2.Response
import java.net.SocketTimeoutException

/** Which answers of `storage/load` settle a submission, and which leave its outcome unknown. */
class LoadResultMappingTest {
  private val apiService: ItemApiService = mock()
  private val repository =
    ItemsRepository(
      apiService,
      mock(),
      mock(),
      mock(),
      mock(),
      mock(),
      mock(),
      mock(),
      Json { ignoreUnknownKeys = true },
    )

  private suspend fun resultOf(failure: Throwable): LoadResult {
    whenever(apiService.saveSelectedItems(any())).doAnswer { throw failure }
    return repository.saveSelectedItems(
      SaveSelectedItemsRequestDto(SaveSelectedItemsRequestDataDto(emptyList(), "key")),
    )
  }

  private fun httpError(
    code: Int,
    body: String = """{"message":"no"}""",
  ) = HttpException(Response.error<Any>(code, body.toResponseBody("application/json".toMediaType())))

  private fun storeJson(
    id: Int,
    quantity: Int,
  ) = """
    {"id":$id,"code":"S$id","name":"Store $id","type":"S","state":"L","createdAt":"","updatedAt":"",
     "expirations":[{"itemId":1,"articleNumber":"ART1","expirationId":11,"expiresAt":"202701","quantity":$quantity}]}
    """

  @Test
  fun `a 409 is read into the failing lines and both fresh stores`() =
    runTest {
      val body =
        """
        {"message":"Insufficient stock.",
         "lines":[{"expirationId":11,"store":"primary","available":2,"requested":5},
                  {"expirationId":11,"store":"driver","available":0,"requested":1}],
         "primaryStore":${storeJson(id = 1, quantity = 2)},
         "driverStore":${storeJson(id = 5, quantity = 0)}}
        """.trimIndent()

      val conflict = (resultOf(httpError(409, body)) as LoadResult.Conflict).conflict

      assertEquals(
        listOf(
          LoadConflictLine(expirationId = 11, store = LoadStoreRole.PRIMARY, available = 2, requested = 5),
          LoadConflictLine(expirationId = 11, store = LoadStoreRole.DRIVER, available = 0, requested = 1),
        ),
        conflict.lines,
      )
      assertEquals(
        2.0,
        conflict.primaryStore.expirations
          .single()
          .quantity,
      )
      assertEquals(5, conflict.driverStore.id)
    }

  @Test
  fun `answers given after the server looked for the key reject the submission`() =
    runTest {
      assertEquals(LoadResult.Rejected, resultOf(httpError(404)))
      assertEquals(LoadResult.Rejected, resultOf(httpError(422)))
      assertEquals(LoadResult.Rejected, resultOf(httpError(409, "unreadable")))
    }

  @Test
  fun `anything else leaves the outcome unknown`() =
    runTest {
      listOf(400, 401, 403, 408, 500, 503).forEach {
        assertEquals(LoadResult.Unknown, resultOf(httpError(it)), "HTTP $it")
      }
      assertEquals(LoadResult.Unknown, resultOf(SocketTimeoutException()))
    }
}
