package com.zephyr.boreal.ui.screens

import com.zephyr.boreal.R
import com.zephyr.boreal.api.dto.response.DataEnvelopeDto
import com.zephyr.boreal.api.dto.response.LoginResponseDto
import com.zephyr.boreal.data.mapper.toEntity
import com.zephyr.boreal.data.repository.DeviceActivationRepository
import com.zephyr.boreal.data.repository.SessionFixture
import com.zephyr.boreal.data.repository.refusal
import com.zephyr.boreal.data.repository.sessionAnswer
import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.store.user.ActivationState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Duration

@OptIn(ExperimentalCoroutinesApi::class)
class UnlockViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val online = MutableStateFlow(true)
  private val connectivity: ConnectivityObserver = mock()

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    whenever(connectivity.isInternetReachable).thenReturn(online)
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private class Phone(
    val fixture: SessionFixture,
    val viewModel: UnlockViewModel,
    private val scope: TestScope,
  ) {
    suspend fun record() = fixture.store.currentState().device

    val state get() = viewModel.uiState.value

    val isLocked get() = fixture.appLock.isLocked.value

    fun settle() = scope.runCurrent()

    fun enter(pin: String) {
      pin.forEach(viewModel::onDigit)
      viewModel.onSubmit()
      scope.runCurrent()
    }

    /** Moves both the clock of the phone and that of the coroutines. */
    fun pass(duration: Duration) {
      // Second by second for short spans, as both clocks move on a phone.
      val step = if (duration <= Duration.ofMinutes(5)) Duration.ofSeconds(1) else duration
      repeat(duration.dividedBy(step).toInt()) {
        fixture.time.advance(step)
        scope.advanceTimeBy(step.toMillis())
        scope.runCurrent()
      }
    }
  }

  private fun phoneTest(block: suspend Phone.() -> Unit) =
    runTest(dispatcher) {
      val fixture = SessionFixture(backgroundScope)
      fixture.activate()
      val activation: DeviceActivationRepository = mock()
      whenever(activation.startOver()).doSuspendableAnswer { fixture.standing.deactivate() }
      val viewModel =
        UnlockViewModel(
          sessionStore = fixture.store,
          verifier = fixture.verifier,
          session = fixture.repository,
          activation = activation,
          appLock = fixture.appLock,
          time = fixture.time,
          connectivityObserver = connectivity,
          applicationScope = backgroundScope,
        )
      runCurrent()
      Phone(fixture, viewModel, this).block()
    }

  @Test
  fun `the right PIN opens the app without waiting for the server`() =
    phoneTest {
      val answer = CompletableDeferred<DataEnvelopeDto<LoginResponseDto>>()
      whenever(fixture.sessionApi.unlock(any())).doSuspendableAnswer { answer.await() }

      enter("246810")

      assertFalse(isLocked)
      assertFalse(answer.isCompleted)
    }

  @Test
  fun `a wrong PIN is counted on the phone and tells how many tries are left`() =
    phoneTest {
      enter("000000")

      assertTrue(isLocked)
      assertEquals(ActivationMessage(R.string.unlock_wrong_pin, 19), state.message)
      assertEquals("", state.pin)
      assertEquals(1, record().failedLocalAttempts)
      verify(fixture.sessionApi, never()).unlock(any())
    }

  @Test
  fun `the fifth wrong PIN starts a wait that counts down and blocks entries`() =
    phoneTest {
      repeat(5) { enter("000000") }
      assertEquals(30, state.waitSeconds)

      pass(Duration.ofSeconds(10))
      assertEquals(20, state.waitSeconds)
      enter("246810")
      assertTrue(isLocked)

      pass(Duration.ofSeconds(20))
      assertEquals(0, state.waitSeconds)
      enter("246810")
      assertFalse(isLocked)
    }

  @Test
  fun `the twentieth wrong PIN leaves only the server to check`() =
    phoneTest {
      fixture.store.recordFailedAttempt(19, null)

      enter("000000")

      assertTrue(record().requiresOnlineUnlock)
    }

  @Test
  fun `after 24 hours without network the phone says it needs a connection`() =
    phoneTest {
      online.value = false
      pass(Duration.ofHours(24))

      assertTrue(state.needsInternet)
      enter("246810")

      assertTrue(isLocked)
      assertEquals(ActivationMessage(R.string.unlock_needs_internet), state.message)
    }

  @Test
  fun `after 24 hours the server checks the PIN before the app opens`() =
    phoneTest {
      whenever(fixture.sessionApi.unlock(any())).thenReturn(sessionAnswer())
      pass(Duration.ofHours(25))

      enter("246810")

      assertFalse(isLocked)
      assertEquals(fixture.time.now().toString(), record().lastServerConfirmedAt)
      assertTrue(fixture.verifier.matches("246810", record().verifierSalt!!, record().localVerifier!!))
    }

  @Test
  fun `a PIN the server refuses stays out and is not checked on the phone afterwards`() =
    phoneTest {
      whenever(fixture.sessionApi.unlock(any()))
        .thenThrow(refusal(401, "invalid_secret", ""","attemptsLeft":15,"retryAfter":30"""))
      pass(Duration.ofHours(25))

      enter("246810")

      assertTrue(isLocked)
      assertEquals(ActivationMessage(R.string.unlock_wrong_pin, 15), state.message)
      assertEquals(30, state.waitSeconds)
      assertTrue(record().requiresOnlineUnlock)
    }

  @Test
  fun `a locked phone shows as such until the user tries again`() =
    phoneTest {
      fixture.standing.lockDevice()
      settle()
      assertTrue(state.isDeviceLocked)

      viewModel.onRetryLockedDevice()
      settle()

      assertFalse(state.isDeviceLocked)
      assertTrue(record().requiresOnlineUnlock)
    }

  @Test
  fun `the prompt names the user without the company code`() =
    phoneTest {
      assertEquals("abc", state.userName)
    }

  @Test
  fun `an accepted PIN keeps the screen busy until it is left`() =
    phoneTest {
      enter("246810")

      assertTrue(state.isBusy)
    }

  @Test
  fun `a pattern that is too short is cleared and not counted`() =
    phoneTest {
      val local = fixture.verifier.create("12369")
      fixture.store.recordSecret(SecretKind.PATTERN, local.value, local.salt)
      settle()

      viewModel.onPatternChange(listOf(1, 2, 3, 6))
      viewModel.onPatternFinished()
      settle()

      assertEquals(emptyList<Int>(), state.pattern)
      assertEquals(ActivationMessage(R.string.secret_setup_pattern_too_short), state.message)
      assertEquals(0, record().failedLocalAttempts)
    }

  @Test
  fun `a user without the app role is let in only once the server has answered`() =
    phoneTest {
      cacheUserWithoutAppRole()
      val answer = CompletableDeferred<DataEnvelopeDto<LoginResponseDto>>()
      whenever(fixture.sessionApi.unlock(any())).doSuspendableAnswer { answer.await() }

      enter("246810")
      assertTrue(isLocked)
      assertTrue(state.isBusy)

      answer.complete(sessionAnswer())
      settle()
      assertFalse(isLocked)
    }

  @Test
  fun `a user without the app role still gets in without a network`() =
    phoneTest {
      cacheUserWithoutAppRole()
      online.value = false
      settle()

      enter("246810")

      assertFalse(isLocked)
    }

  private fun Phone.cacheUserWithoutAppRole() {
    val user = sessionAnswer().data.copy(roles = emptyList()).toEntity()
    whenever(fixture.userDao.getUser()).thenReturn(flowOf(user))
  }

  @Test
  fun `a forgotten PIN needs a confirmation before the activation is dropped`() =
    phoneTest {
      viewModel.onForgotSecret()
      assertTrue(state.showsForgotDialog)
      viewModel.onForgotDismissed()
      settle()
      assertEquals(ActivationState.ACTIVATED, record().activationState)

      viewModel.onForgotSecret()
      viewModel.onForgotConfirmed()
      settle()

      assertEquals(ActivationState.NONE, record().activationState)
    }
}
