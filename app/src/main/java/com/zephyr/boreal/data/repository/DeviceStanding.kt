package com.zephyr.boreal.data.repository

import com.zephyr.boreal.data.local.converters.CacheGroups
import com.zephyr.boreal.data.local.dao.CacheMetadataDao
import com.zephyr.boreal.data.local.dao.UserDao
import com.zephyr.boreal.security.AppLock
import com.zephyr.boreal.security.DeviceKeyManager
import com.zephyr.boreal.store.user.DeactivationNotice
import com.zephyr.boreal.store.user.UserSessionStore
import javax.inject.Inject
import javax.inject.Singleton

/** What happens to the phone when it loses its standing with the server. */
@Singleton
class DeviceStanding
  @Inject
  constructor(
    private val sessionStore: UserSessionStore,
    private val keys: DeviceKeyManager,
    private val userDao: UserDao,
    private val cacheMetadataDao: CacheMetadataDao,
    private val appLock: AppLock,
  ) {
    /** An administrator locked the phone. It stays activated. */
    suspend fun lockDevice() {
      appLock.lock()
      sessionStore.recordDeviceLocked()
    }

    /** Forgets the activation, keys and cached user included. Rounds and receipts are kept. */
    suspend fun deactivate(notice: DeactivationNotice? = null) {
      keys.deleteKeys()
      userDao.clearUser()
      cacheMetadataDao.invalidate(CacheGroups.CURRENT_USER)
      sessionStore.deactivate(notice)
    }
  }
