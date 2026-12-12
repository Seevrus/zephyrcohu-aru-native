package com.zephyr.boreal.di

import android.os.Build
import com.zephyr.boreal.BuildConfig
import com.zephyr.boreal.data.repository.DeviceInfo
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DeviceInfoModule {
  @Provides
  @Singleton
  fun provideDeviceInfo(): DeviceInfo = DeviceInfo(model = Build.MODEL, appVersion = BuildConfig.VERSION_NAME)
}
