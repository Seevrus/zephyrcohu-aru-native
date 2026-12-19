package com.zephyr.boreal.data.repository

import com.zephyr.boreal.api.AuthApiService
import com.zephyr.boreal.data.local.converters.CacheGroups
import com.zephyr.boreal.data.local.dao.CacheMetadataDao
import com.zephyr.boreal.data.local.dao.UserDao
import com.zephyr.boreal.data.mapper.toDomain
import com.zephyr.boreal.data.mapper.toEntity
import com.zephyr.boreal.domain.model.User
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.user.UserSessionStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserRepository
  @Inject
  constructor(
    private val apiService: AuthApiService,
    private val userDao: UserDao,
    connectivityObserver: ConnectivityObserver,
    userSessionStore: UserSessionStore,
    cacheMetadataDao: CacheMetadataDao,
  ) : BaseRepository(connectivityObserver, userSessionStore, cacheMetadataDao) {
    fun getCurrentUser(): Flow<ApiResource<User?>> =
      networkBoundResource(
        query = {
          userDao.getUser().map { entity ->
            entity?.toDomain()
          }
        },
        fetch = {
          apiService.checkToken()
        },
        saveFetchResult = { response ->
          userDao.insertUser(response.toEntity())
        },
        shouldFetch = { it != null },
        queryKey = CacheGroups.CURRENT_USER,
      )

    suspend fun refreshCurrentUser(): ApiResource<User> =
      try {
        val response = apiService.checkToken()
        userDao.insertUser(response.toEntity())
        ApiResource.Success(response.toDomain())
      } catch (e: retrofit2.HttpException) {
        ApiResource.Error("Failed to refresh user: ${e.message()}")
      } catch (e: Exception) {
        ApiResource.Error(e.localizedMessage ?: "Unknown error")
      }
  }
