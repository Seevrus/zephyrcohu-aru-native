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
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class SecretChangeViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val repository: DeviceActivationRepository = mock()

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun changeTest(block: suspend TestScope.(SecretSetupViewModel) -> Unit) =
    runTest(dispatcher) {
      val store = UserSessionStore(InMemoryDataStore(), CoroutineScope(dispatcher))
      store.recordSecret(SecretKind.PIN, "value", "salt")
      val viewModel = SecretSetupViewModel(repository, store, SavedStateHandle(mapOf("change" to true)))
      advanceUntilIdle()
      block(viewModel)
    }

  private fun SecretSetupViewModel.enter(pin: String) {
    pin.forEach(::onDigit)
    onSubmit()
  }

  private fun SecretSetupViewModel.changeTo(
    old: String,
    new: String,
  ) {
    enter(old)
    chooseKind(SecretKind.PIN)
    enter(new)
    enter(new)
  }

  @Test
  fun `a change starts with the current secret, then the new one twice`() =
    changeTest { viewModel ->
      assertEquals(SecretSetupStep.OLD, viewModel.uiState.value.step)
      assertEquals(SecretKind.PIN, viewModel.uiState.value.kind)

      viewModel.enter("111111")
      assertEquals(SecretSetupStep.CHOOSE, viewModel.uiState.value.step)

      viewModel.chooseKind(SecretKind.PATTERN)
      assertEquals(SecretSetupStep.ENTER, viewModel.uiState.value.step)
    }

  @Test
  fun `the new secret is saved together with the old one`() =
    changeTest { viewModel ->
      whenever(repository.setSecret(SecretKind.PIN, "222222", "111111")).thenReturn(ActivationResult.Success(Unit))

      viewModel.changeTo("111111", "222222")
      advanceUntilIdle()

      verify(repository).setSecret(SecretKind.PIN, "222222", "111111")
    }

  @Test
  fun `a wrong current secret goes back to it with the tries left`() =
    changeTest { viewModel ->
      whenever(repository.setSecret(SecretKind.PIN, "222222", "000000"))
        .thenReturn(ActivationResult.Failure(ActivationFailure.WRONG_OLD_SECRET, attemptsLeft = 17))

      viewModel.changeTo("000000", "222222")
      advanceUntilIdle()

      assertEquals(SecretSetupStep.OLD, viewModel.uiState.value.step)
      assertEquals(ActivationMessage(R.string.change_secret_wrong_old, 17), viewModel.uiState.value.message)
    }

  @Test
  fun `during a wait the current secret is asked for again with the time to wait`() =
    changeTest { viewModel ->
      whenever(repository.setSecret(SecretKind.PIN, "222222", "111111"))
        .thenReturn(ActivationResult.Failure(ActivationFailure.RETRY_LATER, retryAfterSeconds = 45))

      viewModel.changeTo("111111", "222222")
      advanceUntilIdle()

      assertEquals(SecretSetupStep.OLD, viewModel.uiState.value.step)
      assertEquals(ActivationMessage(R.string.change_secret_retry_later, 45), viewModel.uiState.value.message)
    }
}
