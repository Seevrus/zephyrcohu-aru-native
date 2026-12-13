package com.zephyr.boreal.ui.screens

import androidx.lifecycle.SavedStateHandle
import com.zephyr.boreal.R
import com.zephyr.boreal.data.repository.ActivationFailure
import com.zephyr.boreal.data.repository.ActivationResult
import com.zephyr.boreal.data.repository.DeviceActivationRepository
import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.store.user.InMemoryDataStore
import com.zephyr.boreal.store.user.UserSessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.anyOrNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class SecretSetupViewModelTest {
  private val repository: DeviceActivationRepository = mock()
  private val testDispatcher = StandardTestDispatcher()
  private lateinit var viewModel: SecretSetupViewModel

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    val store = UserSessionStore(InMemoryDataStore(), CoroutineScope(testDispatcher))
    viewModel = SecretSetupViewModel(repository, store, SavedStateHandle())
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun typePin(pin: String) = pin.forEach(viewModel::onDigit)

  private fun drawPattern(vararg dots: Int) = viewModel.onPatternChange(dots.toList())

  @Test
  fun `it starts by asking which kind the user wants`() {
    assertEquals(SecretSetupStep.CHOOSE, viewModel.uiState.value.step)
  }

  @Test
  fun `choosing a kind moves on to the entry`() {
    viewModel.chooseKind(SecretKind.PIN)

    assertEquals(SecretSetupStep.ENTER, viewModel.uiState.value.step)
    assertEquals(SecretKind.PIN, viewModel.uiState.value.kind)
  }

  // PIN

  @Test
  fun `a pin shorter than six digits is not accepted`() {
    viewModel.chooseKind(SecretKind.PIN)
    typePin("12345")

    viewModel.onSubmit()

    assertEquals(SecretSetupStep.ENTER, viewModel.uiState.value.step)
    assertEquals(
      R.string.secret_setup_pin_too_short,
      viewModel.uiState.value.message
        ?.resId,
    )
  }

  @Test
  fun `a long enough pin goes on to the confirmation with an empty field`() {
    viewModel.chooseKind(SecretKind.PIN)
    typePin("246810")

    viewModel.onSubmit()

    assertEquals(SecretSetupStep.CONFIRM, viewModel.uiState.value.step)
    assertEquals("", viewModel.uiState.value.pin)
  }

  @Test
  fun `backspace removes the last digit`() {
    viewModel.chooseKind(SecretKind.PIN)
    typePin("1234")

    viewModel.onBackspace()

    assertEquals("123", viewModel.uiState.value.pin)
  }

  @Test
  fun `a confirmation that differs restarts the entry`() {
    viewModel.chooseKind(SecretKind.PIN)
    typePin("246810")
    viewModel.onSubmit()
    typePin("246811")

    viewModel.onSubmit()

    assertEquals(SecretSetupStep.ENTER, viewModel.uiState.value.step)
    assertEquals("", viewModel.uiState.value.pin)
    assertEquals(
      R.string.secret_setup_mismatch,
      viewModel.uiState.value.message
        ?.resId,
    )
  }

  @Test
  fun `a confirmed pin is saved and the setup is done`() =
    runTest {
      whenever(repository.setSecret(any(), any(), anyOrNull())).thenReturn(ActivationResult.Success(Unit))
      viewModel.chooseKind(SecretKind.PIN)
      typePin("246810")
      viewModel.onSubmit()
      typePin("246810")

      viewModel.onSubmit()
      advanceUntilIdle()

      verify(repository).setSecret(SecretKind.PIN, "246810", null)
      assertEquals(SecretSetupEvent.Done, viewModel.events.first())
      assertTrue(viewModel.uiState.value.isBusy)
    }

  @Test
  fun `going back returns to the choice and forgets the first entry`() =
    runTest {
      whenever(repository.setSecret(any(), any(), anyOrNull())).thenReturn(ActivationResult.Success(Unit))
      viewModel.chooseKind(SecretKind.PIN)
      typePin("246810")
      viewModel.onSubmit()

      viewModel.backToChoice()

      val state = viewModel.uiState.value
      assertEquals(SecretSetupStep.CHOOSE, state.step)
      assertNull(state.kind)
      assertEquals("", state.pin)

      viewModel.chooseKind(SecretKind.PIN)
      typePin("135790")
      viewModel.onSubmit()
      typePin("246810")
      viewModel.onSubmit()
      advanceUntilIdle()

      assertEquals(
        R.string.secret_setup_mismatch,
        viewModel.uiState.value.message
          ?.resId,
      )
      verify(repository, never()).setSecret(any(), any(), anyOrNull())
    }

  // Pattern

  @Test
  fun `a pattern of fewer than five dots is refused and cleared`() {
    viewModel.chooseKind(SecretKind.PATTERN)
    drawPattern(1, 2, 3, 6)

    viewModel.onPatternFinished()

    assertEquals(SecretSetupStep.ENTER, viewModel.uiState.value.step)
    assertEquals(
      R.string.secret_setup_pattern_too_short,
      viewModel.uiState.value.message
        ?.resId,
    )
    assertTrue(
      viewModel.uiState.value.pattern
        .isEmpty(),
    )
  }

  @Test
  fun `lifting the finger on a long enough pattern goes on to the confirmation`() {
    viewModel.chooseKind(SecretKind.PATTERN)
    drawPattern(1, 4, 7, 8, 9)

    viewModel.onPatternFinished()

    assertEquals(SecretSetupStep.CONFIRM, viewModel.uiState.value.step)
    assertTrue(
      viewModel.uiState.value.pattern
        .isEmpty(),
    )
  }

  @Test
  fun `a pattern drawn by tapping goes on with the next button`() {
    viewModel.chooseKind(SecretKind.PATTERN)
    drawPattern(1, 2, 3, 6, 9)

    viewModel.onSubmit()

    assertEquals(SecretSetupStep.CONFIRM, viewModel.uiState.value.step)
  }

  @Test
  fun `a dot that was already visited is not visited twice`() {
    viewModel.chooseKind(SecretKind.PATTERN)

    viewModel.onPatternChange(listOf(1, 2, 3, 2))

    assertEquals(listOf(1, 2, 3), viewModel.uiState.value.pattern)
  }

  @Test
  fun `a confirmed pattern is saved as its digits`() =
    runTest {
      whenever(repository.setSecret(any(), any(), anyOrNull())).thenReturn(ActivationResult.Success(Unit))
      viewModel.chooseKind(SecretKind.PATTERN)
      drawPattern(1, 4, 7, 8, 9)
      viewModel.onPatternFinished()
      drawPattern(1, 4, 7, 8, 9)

      viewModel.onPatternFinished()
      advanceUntilIdle()

      verify(repository).setSecret(SecretKind.PATTERN, "14789", null)
    }

  @Test
  fun `a different second pattern restarts the entry`() {
    viewModel.chooseKind(SecretKind.PATTERN)
    drawPattern(1, 4, 7, 8, 9)
    viewModel.onPatternFinished()
    drawPattern(1, 2, 3, 6, 9)

    viewModel.onPatternFinished()

    assertEquals(SecretSetupStep.ENTER, viewModel.uiState.value.step)
    assertEquals(
      R.string.secret_setup_mismatch,
      viewModel.uiState.value.message
        ?.resId,
    )
  }

  // Saving fails

  @Test
  fun `a failed save keeps the confirmation so that it can be tried again`() =
    runTest {
      whenever(
        repository.setSecret(any(), any(), anyOrNull()),
      ).thenReturn(ActivationResult.Failure(ActivationFailure.OFFLINE))
      viewModel.chooseKind(SecretKind.PIN)
      typePin("246810")
      viewModel.onSubmit()
      typePin("246810")

      viewModel.onSubmit()
      advanceUntilIdle()

      val state = viewModel.uiState.value
      assertEquals(SecretSetupStep.CONFIRM, state.step)
      assertEquals("246810", state.pin)
      assertEquals(R.string.activation_error_offline, state.message?.resId)
      assertFalse(state.isBusy)
    }

  @Test
  fun `a secret the server already holds asks for a new activation`() =
    runTest {
      whenever(repository.setSecret(any(), any(), anyOrNull()))
        .thenReturn(ActivationResult.Failure(ActivationFailure.SECRET_ALREADY_SET))
      viewModel.chooseKind(SecretKind.PIN)
      typePin("246810")
      viewModel.onSubmit()
      typePin("246810")

      viewModel.onSubmit()
      advanceUntilIdle()

      assertTrue(viewModel.uiState.value.needsReactivation)
      verify(repository, never()).startOver()

      viewModel.restartActivation()
      advanceUntilIdle()

      verify(repository).startOver()
      assertEquals(SecretSetupEvent.RestartActivation, viewModel.events.first())
    }
}
