package com.zephyr.boreal

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.zephyr.boreal.api.AuthApiService
import com.zephyr.boreal.api.AuthInterceptor
import com.zephyr.boreal.api.DeviceAuthApiService
import com.zephyr.boreal.api.ItemApiService
import com.zephyr.boreal.api.PartnerApiService
import com.zephyr.boreal.api.ReceiptApiService
import com.zephyr.boreal.api.RoundApiService
import com.zephyr.boreal.api.StoreApiService
import com.zephyr.boreal.api.dto.response.CheckTokenResponseDto
import com.zephyr.boreal.api.dto.response.CompanyDto
import com.zephyr.boreal.api.dto.response.DataEnvelopeDto
import com.zephyr.boreal.api.dto.response.LoginResponseDto
import com.zephyr.boreal.api.dto.response.NonceDto
import com.zephyr.boreal.api.dto.response.PartialCompanyDto
import com.zephyr.boreal.api.dto.response.PartnerListResponseDataDto
import com.zephyr.boreal.api.dto.response.PartnersListResponseDto
import com.zephyr.boreal.api.dto.response.RoundPartnerListDto
import com.zephyr.boreal.api.dto.response.RoundResponseDataDto
import com.zephyr.boreal.api.dto.response.RoundResponseDto
import com.zephyr.boreal.api.dto.response.RoundStoreDto
import com.zephyr.boreal.api.dto.response.RoundUserDto
import com.zephyr.boreal.api.dto.response.StepUpGrantDto
import com.zephyr.boreal.api.dto.response.StoreResponseDataDto
import com.zephyr.boreal.api.dto.response.StoresResponseDto
import com.zephyr.boreal.api.dto.response.TokenDto
import com.zephyr.boreal.di.NetworkModule
import com.zephyr.boreal.di.SessionApi
import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.domain.model.StoreType
import com.zephyr.boreal.domain.model.UserRole
import com.zephyr.boreal.domain.model.UserState
import com.zephyr.boreal.network.AppUpdateChecker
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.security.DeviceKeyManager
import com.zephyr.boreal.security.LocalVerifier
import com.zephyr.boreal.store.core.ApplicationScope
import com.zephyr.boreal.store.core.StoreModule
import com.zephyr.boreal.store.print.PrintSettingsStore
import com.zephyr.boreal.store.user.StoredToken
import com.zephyr.boreal.store.user.UserSessionStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.UninstallModules
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton

/** What the app sent: enough to check the order of the calls and what travelled with them. */
data class SentRequest(
  val path: String,
  val stepUpGrant: String?,
  val body: String,
)

/** The server, answering from memory. Calls it does not know about get a 404. */
object FakeServer : Interceptor {
  val requests = CopyOnWriteArrayList<SentRequest>()

  private const val NOW = "2026-12-13T08:00:00Z"
  private val token = TokenDto("Bearer", "fake-token", listOf(UserRole.APP), "2099-01-01T00:00:00Z")

  override fun intercept(chain: Interceptor.Chain): Response {
    val request = chain.request()
    val path = request.url.encodedPath
    val body = Buffer().also { request.body?.writeTo(it) }.readUtf8()
    requests.add(SentRequest(path, request.header("X-Step-Up"), body))
    val answer = answerTo(path)

    return Response
      .Builder()
      .request(request)
      .protocol(Protocol.HTTP_1_1)
      .code(if (answer == null) 404 else 200)
      .message("")
      .body((answer ?: "{}").toResponseBody("application/json".toMediaType()))
      .build()
  }

  private fun answerTo(path: String): String? =
    when {
      path.endsWith("auth/nonce") -> Json.encodeToString(DataEnvelopeDto(NonceDto("nonce", 60)))
      path.endsWith("auth/unlock") -> Json.encodeToString(DataEnvelopeDto(session()))
      path.endsWith("auth/step-up") -> Json.encodeToString(DataEnvelopeDto(StepUpGrantDto("grant-1", 120)))
      path.endsWith("users/check-token") -> Json.encodeToString(user())
      path.endsWith("/stores") -> Json.encodeToString(StoresResponseDto(listOf(store())))
      path.endsWith("partner_lists") -> Json.encodeToString(PartnersListResponseDto(listOf(partnerList())))
      path.endsWith("rounds/start") -> Json.encodeToString(RoundResponseDto(round()))
      else -> null
    }

  private fun session() =
    LoginResponseDto(
      id = 1,
      userName = "abc",
      state = UserState.IDLE,
      name = "Teszt Elek",
      isDev = false,
      roles = listOf(UserRole.APP),
      lastActive = NOW,
      createdAt = NOW,
      updatedAt = NOW,
      company = PartialCompanyDto(1, "Company"),
      token = token,
    )

  private fun user() =
    CheckTokenResponseDto(
      id = 1,
      userName = "abc",
      state = UserState.IDLE,
      name = "Teszt Elek",
      isDev = false,
      roles = listOf(UserRole.APP),
      lastActive = NOW,
      createdAt = NOW,
      updatedAt = NOW,
      company = CompanyDto(1, "002", "Company", "HU", "1000", "Budapest", "Fő u. 1.", "felir", "vat", "iban", "bank"),
      token = token,
    )

  private fun store() =
    StoreResponseDataDto(
      id = 2,
      code = "S2",
      name = "Teszt raktár",
      type = StoreType.SECONDARY,
      state = UserState.IDLE,
      firstAvailableSerialNumber = 1,
      lastAvailableSerialNumber = 100,
      yearCode = 26,
      createdAt = NOW,
      updatedAt = NOW,
    )

  private fun partnerList() = PartnerListResponseDataDto(3, "Teszt lista", emptyList(), NOW, NOW)

  private fun round() =
    RoundResponseDataDto(
      id = 4,
      user = RoundUserDto(1, "abc", "Teszt Elek"),
      store = RoundStoreDto(2, "S2", "Teszt raktár"),
      partnerList = RoundPartnerListDto(3, "Teszt lista"),
      roundStarted = "2026-12-13",
    )
}

/**
 * Starting a round from the unlock screen on, against a server that answers from memory: the PIN is
 * asked again, the server grants a step-up, and only the round start carries the grant.
 */
@HiltAndroidTest
@UninstallModules(StoreModule::class, NetworkModule::class)
class StepUpFlowTest {
  @Module
  @InstallIn(SingletonComponent::class)
  object TestStoreModule {
    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Provides
    @Singleton
    fun provideDataStore(
      @ApplicationContext context: Context,
      @ApplicationScope scope: CoroutineScope,
    ): DataStore<Preferences> =
      PreferenceDataStoreFactory.create(scope = scope) {
        File(context.cacheDir, "step_up_test_${System.nanoTime()}.preferences_pb")
      }
  }

  /** The app's own network setup, with [FakeServer] in place of the wire. */
  @Module
  @InstallIn(SingletonComponent::class)
  object FakeNetworkModule {
    @Provides
    @Singleton
    fun provideConnectivityObserver(): ConnectivityObserver =
      object : ConnectivityObserver {
        override val isInternetReachable: StateFlow<Boolean> = MutableStateFlow(true)
      }

    @Provides
    @Singleton
    fun provideAppUpdateChecker(): AppUpdateChecker =
      object : AppUpdateChecker {
        override suspend fun isUpdateAvailable() = false
      }

    @Provides
    @Singleton
    fun provideJson(): Json = NetworkModule.provideJson()

    @Provides
    @Singleton
    fun provideRetrofit(
      authInterceptor: AuthInterceptor,
      json: Json,
    ): Retrofit =
      Retrofit
        .Builder()
        .baseUrl(BuildConfig.BASE_URL)
        .client(
          OkHttpClient
            .Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(FakeServer)
            .build(),
        ).addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    @SessionApi
    fun provideSessionApiService(retrofit: Retrofit): DeviceAuthApiService =
      NetworkModule.provideDeviceAuthApiService(retrofit)

    @Provides
    @Singleton
    fun provideDeviceAuthApiService(retrofit: Retrofit): DeviceAuthApiService =
      NetworkModule.provideDeviceAuthApiService(retrofit)

    @Provides
    @Singleton
    fun provideAuthApiService(retrofit: Retrofit): AuthApiService = NetworkModule.provideAuthApiService(retrofit)

    @Provides
    @Singleton
    fun provideStoreApiService(retrofit: Retrofit): StoreApiService = NetworkModule.provideStoreApiService(retrofit)

    @Provides
    @Singleton
    fun providePartnerApiService(retrofit: Retrofit): PartnerApiService =
      NetworkModule.providePartnerApiService(retrofit)

    @Provides
    @Singleton
    fun provideItemApiService(retrofit: Retrofit): ItemApiService = NetworkModule.provideItemApiService(retrofit)

    @Provides
    @Singleton
    fun provideRoundApiService(retrofit: Retrofit): RoundApiService = NetworkModule.provideRoundApiService(retrofit)

    @Provides
    @Singleton
    fun provideReceiptApiService(retrofit: Retrofit): ReceiptApiService =
      NetworkModule.provideReceiptApiService(retrofit)
  }

  private val hiltRule = HiltAndroidRule(this)
  private val composeTestRule = createEmptyComposeRule()

  @get:Rule
  val ruleChain: RuleChain = RuleChain.outerRule(hiltRule).around(composeTestRule)

  @Inject
  lateinit var sessionStore: UserSessionStore

  @Inject
  lateinit var keys: DeviceKeyManager

  @Inject
  lateinit var printSettings: PrintSettingsStore

  private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

  private fun string(id: Int) = context.getString(id)

  private fun waitForText(text: String) =
    composeTestRule.waitUntil(WAIT_MS) { composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

  private fun waitForTag(tag: String) =
    composeTestRule.waitUntil(WAIT_MS) { composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

  private fun tapText(text: String) {
    waitForText(text)
    composeTestRule.onAllNodesWithText(text).onFirst().performClick()
  }

  private fun enter(
    pin: String,
    confirmTag: String,
  ) {
    pin.forEach { composeTestRule.onNodeWithTag("pin_key_$it").performScrollTo().performClick() }
    composeTestRule.onNodeWithTag(confirmTag).performScrollTo().performClick()
  }

  private fun activatePhone() {
    keys.generateKeyPair()
    val verifier = LocalVerifier(keys).create(PIN)
    runBlocking {
      sessionStore.recordActivationRequest(7, keys.fingerprint(), "abc@002")
      sessionStore.recordActivated(StoredToken("token", "2099-01-01T00:00:00Z"), Instant.now().toString())
      sessionStore.recordSecret(SecretKind.PIN, verifier.value, verifier.salt)
      // The rounds are only open to a phone with a printer chosen.
      printSettings.updateSettings(selectedPrinterMacAddress = "00:11:22:33:44:55", printFullStorageList = false)
    }
  }

  @Test
  fun startingARoundAsksForThePinAgainAndSendsTheGrant() {
    hiltRule.inject()
    FakeServer.requests.clear()
    activatePhone()

    ActivityScenario.launch(MainActivity::class.java).use {
      waitForTag("unlock_submit")
      enter(PIN, "unlock_submit")

      tapText(string(R.string.tile_rounds))
      tapText(string(R.string.tile_errands_start))

      // The store and then the partner list, each from its own dropdown.
      tapText(string(R.string.dropdown_default_placeholder))
      tapText("Teszt raktár")
      tapText(string(R.string.dropdown_default_placeholder))
      tapText("Teszt lista")
      // The title of the screen says the same as its button.
      composeTestRule
        .onNode(hasText(string(R.string.start_errand_button_label)) and hasClickAction())
        .performScrollTo()
        .performClick()

      waitForTag("step_up_dialog")
      composeTestRule.onNodeWithText(string(R.string.step_up_title)).assertIsDisplayed()
      assertTrue(FakeServer.requests.none { it.path.endsWith("rounds/start") })
      enter(PIN, "step_up_confirm")

      composeTestRule.waitUntil(WAIT_MS) {
        FakeServer.requests.any { it.path.endsWith("rounds/start") } &&
          composeTestRule.onAllNodesWithTag("step_up_dialog").fetchSemanticsNodes().isEmpty()
      }
    }

    val sent = FakeServer.requests.toList()
    val stepUp = sent.single { it.path.endsWith("auth/step-up") }
    val start = sent.single { it.path.endsWith("rounds/start") }
    assertTrue(sent.indexOf(stepUp) < sent.indexOf(start))
    assertTrue(""""purpose":"start_round"""" in stepUp.body)
    assertTrue(""""secret":"$PIN"""" in stepUp.body)
    assertNull(stepUp.stepUpGrant)
    assertEquals("grant-1", start.stepUpGrant)
    assertTrue(sent.none { it !== start && it.stepUpGrant != null })
  }

  private companion object {
    const val PIN = "246810"
    const val WAIT_MS = 10_000L
  }
}
