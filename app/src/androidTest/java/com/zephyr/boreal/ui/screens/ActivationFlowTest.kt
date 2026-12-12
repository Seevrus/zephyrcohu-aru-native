package com.zephyr.boreal.ui.screens

import android.content.Context
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.zephyr.boreal.api.DeviceAuthApiService
import com.zephyr.boreal.api.dto.request.ActivateDeviceRequestDto
import com.zephyr.boreal.api.dto.request.ActivationRequestDto
import com.zephyr.boreal.api.dto.request.SetSecretRequestDto
import com.zephyr.boreal.api.dto.response.ActivationRequestedDto
import com.zephyr.boreal.api.dto.response.DataEnvelopeDto
import com.zephyr.boreal.api.dto.response.LoginResponseDto
import com.zephyr.boreal.api.dto.response.NonceDto
import com.zephyr.boreal.api.dto.response.PartialCompanyDto
import com.zephyr.boreal.api.dto.response.SecretSetDto
import com.zephyr.boreal.api.dto.response.TokenDto
import com.zephyr.boreal.data.local.UserEntity
import com.zephyr.boreal.data.local.dao.UserDao
import com.zephyr.boreal.data.repository.DeviceActivationRepository
import com.zephyr.boreal.data.repository.DeviceInfo
import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.domain.model.UserRole
import com.zephyr.boreal.domain.model.UserState
import com.zephyr.boreal.security.AndroidKeystoreDeviceKeyManager
import com.zephyr.boreal.security.KeyEncoding
import com.zephyr.boreal.security.LocalVerifier
import com.zephyr.boreal.store.user.ActivationState
import com.zephyr.boreal.store.user.UserSessionStore
import com.zephyr.boreal.ui.theme.BorealTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.File
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * The whole activation on a device: the real screens, view models, repository and Android Keystore
 * key, against a fake server that checks every signature the way the backend does.
 */
class ActivationFlowTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private val keys = AndroidKeystoreDeviceKeyManager()
  private val fakeServer = FakeServer()
  private lateinit var dataStore: DataStore<Preferences>
  private lateinit var sessionStore: UserSessionStore
  private lateinit var file: File

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    file = File(context.cacheDir, "activation_flow_${System.nanoTime()}.preferences_pb")
    dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }
    sessionStore = UserSessionStore(dataStore, scope)
    keys.deleteKeys()

    val repository =
      DeviceActivationRepository(
        api = fakeServer,
        keys = keys,
        verifier = LocalVerifier(keys),
        userDao = NoUserDao,
        sessionStore = sessionStore,
        deviceInfo = DeviceInfo(model = "Test phone", appVersion = "0.0.0"),
        json = Json { ignoreUnknownKeys = true },
      )
    val activation = ActivationViewModel(repository, sessionStore, SavedStateHandle())
    val secretSetup = SecretSetupViewModel(repository)

    composeTestRule.setContent {
      BorealTheme {
        val navController = rememberNavController()
        NavHost(navController = navController, startDestination = "activation") {
          composable("activation") {
            ActivationScreen(onActivated = { navController.navigate("secret_setup") }, viewModel = activation)
          }
          composable("secret_setup") {
            SecretSetupScreen(
              onDone = { navController.navigate("main") },
              onRestartActivation = {},
              viewModel = secretSetup,
            )
          }
          composable("main") { Text("MAIN", modifier = Modifier.testTag("main")) }
        }
      }
    }
  }

  @After
  fun tearDown() {
    keys.deleteKeys()
    file.delete()
  }

  private fun waitFor(tag: String) {
    composeTestRule.waitUntil(WAIT_MS) { composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
  }

  private fun requestActivation() {
    composeTestRule.onNode(hasSetTextAction()).performTextInput("abc")
    composeTestRule.onNodeWithTag("activation_request").performScrollTo().performClick()
    waitFor("activation_fingerprint")
  }

  private fun enterCode(code: String) {
    composeTestRule.onNode(hasSetTextAction()).performTextInput(code)
    composeTestRule.onNodeWithTag("activation_activate").performScrollTo().performClick()
  }

  private fun typePin(pin: String) {
    pin.forEach { composeTestRule.onNodeWithTag("pin_key_$it").performScrollTo().performClick() }
    composeTestRule.onNodeWithTag("secret_next").performScrollTo().performClick()
  }

  @Test
  fun aPhoneIsActivatedAndGetsAPinWithKeysTheServerAccepts() {
    requestActivation()
    composeTestRule
      .onNodeWithTag("activation_fingerprint")
      .assertTextEquals(
        *keys
          .fingerprint()
          .split('-')
          .mapIndexed { i, group ->
            if (i <
              3
            ) {
              "$group-"
            } else {
              group
            }
          }.toTypedArray(),
      )
    composeTestRule.onNodeWithTag("activation_requested_user").assertTextEquals("abc@002")

    enterCode(CODE)
    waitFor("secret_choose_pin")
    composeTestRule.onNodeWithTag("secret_choose_pin").performScrollTo().performClick()
    typePin("246810")
    typePin("246810")
    waitFor("main")

    assertEquals("246810", fakeServer.secretSet?.secret)
    assertEquals("pin", fakeServer.secretSet?.kind)
    val device = runBlocking { sessionStore.currentState().device }
    assertEquals(ActivationState.ACTIVATED, device.activationState)
    assertTrue(device.hasSecret)
    assertEquals(SecretKind.PIN, device.secretKind)
  }

  @Test
  fun aWrongCodeIsRefusedAndTheRightOneStillWorks() {
    requestActivation()

    enterCode("00000000")
    composeTestRule.waitUntil(WAIT_MS) {
      composeTestRule.onAllNodes(hasText("Még 4 próbálkozás", substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    enterCode(CODE)
    waitFor("secret_choose_pattern")
  }

  @Test
  fun aPatternIsSetByTappingItsDots() {
    requestActivation()
    enterCode(CODE)
    waitFor("secret_choose_pattern")
    composeTestRule.onNodeWithTag("secret_choose_pattern").performScrollTo().performClick()

    listOf(1, 4, 7, 8, 9).forEach { composeTestRule.onNodeWithTag("pattern_dot_$it").performScrollTo().performClick() }
    composeTestRule.onNodeWithTag("secret_next").performScrollTo().performClick()
    listOf(1, 4, 7, 8, 9).forEach { composeTestRule.onNodeWithTag("pattern_dot_$it").performScrollTo().performClick() }
    composeTestRule.onNodeWithTag("secret_next").performScrollTo().performClick()
    waitFor("main")

    assertEquals("14789", fakeServer.secretSet?.secret)
    assertEquals("pattern", fakeServer.secretSet?.kind)
  }

  private object NoUserDao : UserDao {
    override fun getUser(): Flow<UserEntity?> = flowOf(null)

    override suspend fun insertUser(user: UserEntity): Long = 1L

    override suspend fun clearUser(): Int = 0
  }

  /** What the backend does with the phone's key and signatures, minus the database. */
  private class FakeServer : DeviceAuthApiService {
    var secretSet: SetSecretRequestDto? = null
    private var phoneKey: PublicKey? = null

    private fun httpError(
      code: Int,
      body: String = "{}",
    ) = HttpException(Response.error<Any>(code, body.toResponseBody("application/json".toMediaType())))

    private fun isSigned(
      signature: String,
      data: String,
    ): Boolean =
      Signature
        .getInstance("SHA256withECDSA")
        .apply {
          initVerify(phoneKey)
          update(data.toByteArray())
        }.verify(Base64.getDecoder().decode(signature))

    override suspend fun requestActivation(request: ActivationRequestDto): DataEnvelopeDto<ActivationRequestedDto> {
      val body =
        request.publicKey
          .lineSequence()
          .filterNot { it.startsWith("-----") }
          .joinToString("")
      phoneKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getMimeDecoder().decode(body)))
      return DataEnvelopeDto(ActivationRequestedDto(REQUEST_ID, KeyEncoding.fingerprint(phoneKey!!.encoded)))
    }

    override suspend fun activate(request: ActivateDeviceRequestDto): DataEnvelopeDto<LoginResponseDto> {
      if (!isSigned(request.signature, "${request.requestId}:${request.code}")) throw httpError(401)
      if (request.code != CODE) throw httpError(422, """{"reason":"invalid_code","attemptsLeft":4}""")

      return DataEnvelopeDto(
        LoginResponseDto(
          id = 1,
          userName = "abc",
          state = UserState.IDLE,
          name = "Teszt Elek",
          isDev = false,
          roles = listOf(UserRole.APP),
          lastActive = "2026-12-12 20:13:29",
          createdAt = "2026-12-12T19:13:29.000000Z",
          updatedAt = "2026-12-12T19:13:29.000000Z",
          company = PartialCompanyDto(1, "Company"),
          token = TokenDto("Bearer", "1|token", listOf(UserRole.APP), "2099-01-01T00:00:00.000000Z"),
        ),
      )
    }

    override suspend fun nonce(): DataEnvelopeDto<NonceDto> = DataEnvelopeDto(NonceDto(NONCE, 60))

    override suspend fun setSecret(request: SetSecretRequestDto): DataEnvelopeDto<SecretSetDto> {
      if (request.nonce != NONCE || !isSigned(request.nonceSignature, NONCE)) throw httpError(401)
      secretSet = request
      return DataEnvelopeDto(SecretSetDto(request.kind))
    }
  }

  private companion object {
    const val WAIT_MS = 10_000L
    const val REQUEST_ID = 7
    const val CODE = "12345678"
    const val NONCE = "nonce-1"
  }
}
