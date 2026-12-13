package com.zephyr.boreal.data.repository

import com.zephyr.boreal.api.AuthApiService
import com.zephyr.boreal.api.dto.response.TokenDto
import com.zephyr.boreal.data.local.dao.CacheMetadataDao
import com.zephyr.boreal.data.local.dao.UserDao
import com.zephyr.boreal.domain.model.UserRole
import com.zephyr.boreal.domain.model.UserState
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.user.UserSessionStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

class UserRepositoryTest {
  private lateinit var repository: UserRepository
  private val apiService: AuthApiService = mock()
  private val userDao: UserDao = mock()
  private val userSessionStore: UserSessionStore = mock()
  private val connectivityObserver: ConnectivityObserver = mock()
  private val cacheMetadataDao: CacheMetadataDao = mock()

  @BeforeEach
  fun setUp() {
    val stateFlow =
      MutableStateFlow(
        com.zephyr.boreal.store.user.UserState(
          storedToken =
            com.zephyr.boreal.store.user.StoredToken(
              token = "mock_token",
              expiresAt = "2099-01-01T00:00:00Z",
            ),
        ),
      )
    whenever(userSessionStore.userState).thenReturn(stateFlow)
    val connectivityFlow = MutableStateFlow(true)
    whenever(connectivityObserver.isInternetReachable).thenReturn(connectivityFlow)
    repository =
      UserRepository(
        apiService,
        userDao,
        connectivityObserver,
        userSessionStore,
        cacheMetadataDao,
      )
  }

  private val mockCheckTokenResponse =
    com.zephyr.boreal.api.dto.response.CheckTokenResponseDto(
      id = 1,
      userName = "test@company",
      state = UserState.IDLE,
      name = "Test User",
      phoneNumber = null,
      isDev = false,
      roles = listOf(UserRole.ADMIN),
      storeInUseId = null,
      storeOwnedId = null,
      lastActive = "2026-04-03T10:00:00Z",
      createdAt = "2026-04-03T09:00:00Z",
      updatedAt = "2026-04-03T09:00:00Z",
      company =
        com.zephyr.boreal.api.dto.response.CompanyDto(
          id = 3,
          code = "CODE",
          name = "Company 3",
          country = "HU",
          postalCode = "1234",
          city = "City",
          address = "Address",
          felir = "FELIR",
          vatNumber = "12345678-1-11",
          iban = "IBAN",
          bankAccount = "BANK",
        ),
      token = TokenDto("Bearer", "mocked_token", listOf(UserRole.ADMIN)),
    )

  @Test
  fun `refreshCurrentUser should fetch from network, save to dao, and return success`() =
    runTest {
      whenever(apiService.checkToken()).thenReturn(mockCheckTokenResponse)

      val result = repository.refreshCurrentUser()

      assertTrue(result is ApiResource.Success)
      verify(apiService).checkToken()
      verify(userDao).insertUser(any())
    }

  @Test
  fun `refreshCurrentUser should return error on failure`() =
    runTest {
      val responseBody = "Unauthorized".toResponseBody("application/json".toMediaType())
      val error = retrofit2.HttpException(retrofit2.Response.error<Any>(401, responseBody))
      whenever(apiService.checkToken()).thenThrow(error)

      val result = repository.refreshCurrentUser()

      assertTrue(result is ApiResource.Error)
      verify(apiService).checkToken()
    }
}
