package com.zephyr.boreal.di

import android.content.Context
import com.zephyr.boreal.BuildConfig
import com.zephyr.boreal.api.AuthApiService
import com.zephyr.boreal.api.AuthInterceptor
import com.zephyr.boreal.api.DeviceAuthApiService
import com.zephyr.boreal.api.ItemApiService
import com.zephyr.boreal.api.PartnerApiService
import com.zephyr.boreal.api.ReceiptApiService
import com.zephyr.boreal.api.RoundApiService
import com.zephyr.boreal.api.StoreApiService
import com.zephyr.boreal.api.TokenAuthenticator
import com.zephyr.boreal.api.redactingLoggingInterceptor
import com.zephyr.boreal.network.AndroidConnectivityObserver
import com.zephyr.boreal.network.AppUpdateChecker
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.network.PlayAppUpdateChecker
import com.zephyr.boreal.store.core.ApplicationScope
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

/** The device API on a client that does not renew sessions, for the calls that make them. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class SessionApi

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
  // Laravel's default max_execution_time is 30s. The client timeout must be
  // at least that long, otherwise OkHttp's 10s default fires before the
  // backend does: the app reports a timeout while the backend keeps running
  // the request to completion (e.g. finishing an unlock the user never sees
  // confirmed).
  private val NETWORK_TIMEOUT = 30L to TimeUnit.SECONDS

  @Provides
  @Singleton
  fun provideConnectivityObserver(
    @ApplicationContext context: Context,
    @ApplicationScope scope: CoroutineScope,
  ): ConnectivityObserver = AndroidConnectivityObserver(context, scope)

  @Provides
  @Singleton
  fun provideAppUpdateChecker(
    @ApplicationContext context: Context,
  ): AppUpdateChecker = PlayAppUpdateChecker(context)

  @Provides
  @Singleton
  fun provideJson(): Json =
    Json {
      ignoreUnknownKeys = true
      coerceInputValues = true
    }

  private fun clientBuilder(): OkHttpClient.Builder =
    OkHttpClient
      .Builder()
      .connectTimeout(NETWORK_TIMEOUT.first, NETWORK_TIMEOUT.second)
      .readTimeout(NETWORK_TIMEOUT.first, NETWORK_TIMEOUT.second)
      .writeTimeout(NETWORK_TIMEOUT.first, NETWORK_TIMEOUT.second)

  private fun retrofit(
    client: OkHttpClient,
    json: Json,
  ): Retrofit =
    Retrofit
      .Builder()
      .baseUrl(BuildConfig.BASE_URL)
      .client(client)
      .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
      .build()

  @Provides
  @Singleton
  fun provideOkHttpClient(
    authInterceptor: AuthInterceptor,
    tokenAuthenticator: TokenAuthenticator,
  ): OkHttpClient =
    clientBuilder()
      .addInterceptor(authInterceptor)
      .addInterceptor(redactingLoggingInterceptor())
      .authenticator(tokenAuthenticator)
      .build()

  @Provides
  @Singleton
  fun provideRetrofit(
    okHttpClient: OkHttpClient,
    json: Json,
  ): Retrofit = retrofit(okHttpClient, json)

  @Provides
  @Singleton
  @SessionApi
  fun provideSessionApiService(json: Json): DeviceAuthApiService {
    val client =
      clientBuilder()
        .addInterceptor { chain ->
          chain.proceed(
            chain
              .request()
              .newBuilder()
              .header("Accept", "application/json")
              .build(),
          )
        }.addInterceptor(redactingLoggingInterceptor())
        .build()

    return retrofit(client, json).create(DeviceAuthApiService::class.java)
  }

  @Provides
  @Singleton
  fun provideAuthApiService(retrofit: Retrofit): AuthApiService = retrofit.create(AuthApiService::class.java)

  @Provides
  @Singleton
  fun provideDeviceAuthApiService(retrofit: Retrofit): DeviceAuthApiService =
    retrofit.create(DeviceAuthApiService::class.java)

  @Provides
  @Singleton
  fun provideStoreApiService(retrofit: Retrofit): StoreApiService = retrofit.create(StoreApiService::class.java)

  @Provides
  @Singleton
  fun providePartnerApiService(retrofit: Retrofit): PartnerApiService = retrofit.create(PartnerApiService::class.java)

  @Provides
  @Singleton
  fun provideItemApiService(retrofit: Retrofit): ItemApiService = retrofit.create(ItemApiService::class.java)

  @Provides
  @Singleton
  fun provideRoundApiService(retrofit: Retrofit): RoundApiService = retrofit.create(RoundApiService::class.java)

  @Provides
  @Singleton
  fun provideReceiptApiService(retrofit: Retrofit): ReceiptApiService = retrofit.create(ReceiptApiService::class.java)
}
