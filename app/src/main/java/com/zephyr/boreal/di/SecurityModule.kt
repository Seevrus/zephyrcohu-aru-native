package com.zephyr.boreal.di

import com.zephyr.boreal.security.AndroidKeystoreDeviceKeyManager
import com.zephyr.boreal.security.DeviceKeyManager
import com.zephyr.boreal.security.SystemTimeSource
import com.zephyr.boreal.security.TimeSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class SecurityModule {
  @Binds
  @Singleton
  abstract fun bindDeviceKeyManager(impl: AndroidKeystoreDeviceKeyManager): DeviceKeyManager

  @Binds
  abstract fun bindTimeSource(impl: SystemTimeSource): TimeSource
}
