package com.zephyr.boreal.ui.screens

import com.zephyr.boreal.R
import com.zephyr.boreal.data.repository.ActivationFailure
import com.zephyr.boreal.data.repository.ActivationResult
import com.zephyr.boreal.data.repository.DeviceActivationRepository
import com.zephyr.boreal.store.user.ActivationState
import com.zephyr.boreal.store.user.DeactivationNotice
import com.zephyr.boreal.store.user.DeviceRecord
import com.zephyr.boreal.store.user.UserSessionStore
import com.zephyr.boreal.store.user.UserState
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
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.inOrder
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class ActivationViewModelTest {
  private val repository: DeviceActivationRepository = mock()
  private val store: UserSessionStore = mock()
  private val testDispatcher = StandardTestDispatcher()

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private suspend fun storedAs(device: DeviceRecord) {
    whenever(store.currentState()).thenReturn(UserState(device = device))
  }

  private suspend fun viewModel(): ActivationViewModel {
    val viewModel = ActivationViewModel(repository, store)
    testDispatcher.scheduler.advanceUntilIdle()
    return viewModel
  }

  // Starting, and resuming after the process died

  @Test
  fun `a fresh install starts with the user code, pre-filled with the last one`() =
    runTest {
      storedAs(DeviceRecord(userCode = "abc@002"))

      val state = viewModel().uiState.value

      assertEquals(ActivationStep.USER_CODE, state.step)
      assertEquals("abc@002", state.userCode)
    }

  @Test
  fun `a pending request resumes at the code, with its fingerprint`() =
    runTest {
      storedAs(
        DeviceRecord(
          activationState = ActivationState.REQUESTED,
          requestId = 7,
          fingerprint = "C885-5924-6A8D-5DD2",
          userCode = "abc@002",
        ),
      )

      val state = viewModel().uiState.value

      assertEquals(ActivationStep.WAITING, state.step)
      assertEquals("C885-5924-6A8D-5DD2", state.fingerprint)
    }

  @Test
  fun `an activated phone has nothing to do here`() =
    runTest {
      storedAs(DeviceRecord(activationState = ActivationState.ACTIVATED))

      val viewModel = viewModel()

      assertEquals(ActivationEvent.Activated, viewModel.events.first())
    }

  @Test
  fun `a phone that lost its activation is told why`() =
    runTest {
      storedAs(DeviceRecord(userCode = "abc@002", notice = DeactivationNotice.REVOKED))
      assertEquals(ActivationMessage(R.string.activation_notice_revoked), viewModel().uiState.value.message)

      storedAs(DeviceRecord(notice = DeactivationNotice.KEY_MISMATCH))
      assertEquals(ActivationMessage(R.string.activation_notice_key_mismatch), viewModel().uiState.value.message)
    }

  // Asking for an activation

  @Test
  fun `a malformed user code is refused without asking the server`() =
    runTest {
      storedAs(DeviceRecord())
      val viewModel = viewModel()

      viewModel.onUserNameChange(" ")
      viewModel.submitUserCode()
      advanceUntilIdle()

      assertEquals(
        R.string.activation_error_user_code_format,
        viewModel.uiState.value.message
          ?.resId,
      )
      verify(repository, never()).requestActivation(any())
    }

  @Test
  fun `an accepted request waits for the code and shows the fingerprint`() =
    runTest {
      storedAs(DeviceRecord())
      whenever(repository.requestActivation("abc@002")).thenReturn(ActivationResult.Success("C885-5924-6A8D-5DD2"))
      val viewModel = viewModel()

      viewModel.onUserNameChange(" abc ")
      viewModel.submitUserCode()
      advanceUntilIdle()

      val state = viewModel.uiState.value
      assertEquals(ActivationStep.WAITING, state.step)
      assertEquals("C885-5924-6A8D-5DD2", state.fingerprint)
      assertEquals("abc@002", state.userCode)
      assertNull(state.message)
    }

  @Test
  fun `the user name and the chosen company are put together as the user code`() =
    runTest {
      storedAs(DeviceRecord())
      whenever(repository.requestActivation("abc@003")).thenReturn(ActivationResult.Success("C885-5924-6A8D-5DD2"))
      val viewModel = viewModel()

      viewModel.onUserNameChange("abc")
      viewModel.onCompanyCodeChange("003")
      viewModel.submitUserCode()
      advanceUntilIdle()

      verify(repository).requestActivation("abc@003")
    }

  @Test
  fun `a request without a connection stays on the user code and says so`() =
    runTest {
      storedAs(DeviceRecord())
      whenever(repository.requestActivation(any())).thenReturn(ActivationResult.Failure(ActivationFailure.OFFLINE))
      val viewModel = viewModel()

      viewModel.onUserNameChange("abc")
      viewModel.submitUserCode()
      advanceUntilIdle()

      assertEquals(ActivationStep.USER_CODE, viewModel.uiState.value.step)
      assertEquals(
        R.string.activation_error_offline,
        viewModel.uiState.value.message
          ?.resId,
      )
    }

  // Entering the code

  private suspend fun waitingViewModel(): ActivationViewModel {
    storedAs(
      DeviceRecord(
        activationState = ActivationState.REQUESTED,
        requestId = 7,
        fingerprint = "C885-5924-6A8D-5DD2",
        userCode = "abc@002",
      ),
    )
    return viewModel()
  }

  @Test
  fun `the code takes only digits, eight at most`() =
    runTest {
      val viewModel = waitingViewModel()

      viewModel.onCodeChange("12ab34567890")

      assertEquals("12345678", viewModel.uiState.value.code)
    }

  @Test
  fun `a short code is not sent`() =
    runTest {
      val viewModel = waitingViewModel()

      viewModel.onCodeChange("1234")
      viewModel.submitCode()
      advanceUntilIdle()

      verify(repository, never()).activate(any())
    }

  @Test
  fun `the right code activates the phone`() =
    runTest {
      whenever(repository.activate("12345678")).thenReturn(ActivationResult.Success(Unit))
      val viewModel = waitingViewModel()

      viewModel.onCodeChange("12345678")
      viewModel.submitCode()
      advanceUntilIdle()

      assertEquals(ActivationEvent.Activated, viewModel.events.first())
    }

  @Test
  fun `a wrong code says how many attempts are left and clears the field`() =
    runTest {
      whenever(repository.activate(any())).thenReturn(ActivationResult.Failure(ActivationFailure.INVALID_CODE, 3))
      val viewModel = waitingViewModel()

      viewModel.onCodeChange("00000000")
      viewModel.submitCode()
      advanceUntilIdle()

      val state = viewModel.uiState.value
      assertEquals(ActivationStep.WAITING, state.step)
      assertEquals(ActivationMessage(R.string.activation_error_invalid_code, 3), state.message)
      assertEquals("", state.code)
    }

  @Test
  fun `a request nobody approved yet stays and says so`() =
    runTest {
      whenever(repository.activate(any())).thenReturn(ActivationResult.Failure(ActivationFailure.NOT_APPROVED))
      val viewModel = waitingViewModel()

      viewModel.onCodeChange("12345678")
      viewModel.submitCode()
      advanceUntilIdle()

      assertEquals(ActivationStep.WAITING, viewModel.uiState.value.step)
      assertEquals(
        R.string.activation_error_not_approved,
        viewModel.uiState.value.message
          ?.resId,
      )
    }

  @Test
  fun `the fifth wrong code ends the request and goes back to the start`() =
    runTest {
      whenever(repository.activate(any())).thenReturn(ActivationResult.Failure(ActivationFailure.ATTEMPTS_EXHAUSTED))
      val viewModel = waitingViewModel()

      viewModel.onCodeChange("12345678")
      viewModel.submitCode()
      advanceUntilIdle()

      verify(repository).startOver()
      assertEquals(ActivationStep.USER_CODE, viewModel.uiState.value.step)
      assertEquals("abc@002", viewModel.uiState.value.userCode)
      assertEquals(
        R.string.activation_error_attempts_exhausted,
        viewModel.uiState.value.message
          ?.resId,
      )
    }

  @Test
  fun `a request that expired or was denied goes back to the start`() =
    runTest {
      whenever(repository.activate(any())).thenReturn(ActivationResult.Failure(ActivationFailure.REQUEST_DEAD))
      val viewModel = waitingViewModel()

      viewModel.onCodeChange("12345678")
      viewModel.submitCode()
      advanceUntilIdle()

      verify(repository).startOver()
      assertEquals(ActivationStep.USER_CODE, viewModel.uiState.value.step)
      assertEquals(
        R.string.activation_error_request_dead,
        viewModel.uiState.value.message
          ?.resId,
      )
    }

  @Test
  fun `a new request forgets the pending one and asks for the user code again`() =
    runTest {
      val viewModel = waitingViewModel()

      viewModel.newRequest()
      advanceUntilIdle()

      inOrder(repository) { verify(repository).startOver() }
      val state = viewModel.uiState.value
      assertEquals(ActivationStep.USER_CODE, state.step)
      assertEquals("abc@002", state.userCode)
      assertNull(state.fingerprint)
    }
}
