package com.zephyr.boreal.ui.screens

import com.zephyr.boreal.R
import com.zephyr.boreal.data.repository.SessionRepository
import com.zephyr.boreal.data.repository.StepUpResult
import com.zephyr.boreal.data.repository.UnlockResult
import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.domain.model.StepUpPurpose
import com.zephyr.boreal.store.user.InMemoryDataStore
import com.zephyr.boreal.store.user.UserSessionStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class StepUpPromptTest {
  private val session: SessionRepository = mock()
  private val grants = mutableListOf<String>()

  private class Fixture(
    val scope: TestScope,
    val prompt: StepUpPrompt,
  )

  private fun promptTest(
    kind: SecretKind = SecretKind.PIN,
    block: suspend Fixture.() -> Unit,
  ) = runTest {
    val store = UserSessionStore(InMemoryDataStore(), backgroundScope)
    store.recordSecret(kind, "verifier", "salt")
    val fixture = Fixture(this, StepUpPrompt(session, store))
    fixture.prompt.open(this)
    runCurrent()
    fixture.block()
  }

  private fun Fixture.state() = prompt.state.value

  private fun Fixture.type(pin: String) = pin.forEach(prompt::onDigit)

  private fun Fixture.submit() {
    prompt.submit(scope, StepUpPurpose.START_ROUND) { grants.add(it) }
    scope.runCurrent()
  }

  private suspend fun answers(vararg results: StepUpResult) {
    whenever(session.stepUp(any(), any())).thenReturn(results.first(), *results.drop(1).toTypedArray())
  }

  private fun refused(result: UnlockResult) = StepUpResult.Refused(result)

  @Test
  fun `it opens with the kind of secret the user has`() =
    promptTest(SecretKind.PATTERN) {
      assertEquals(SecretKind.PATTERN, state()?.kind)
    }

  @Test
  fun `the operation gets the grant and the dialog closes after it`() =
    promptTest {
      answers(StepUpResult.Granted("grant-1"))
      val operation = CompletableDeferred<Unit>()
      type("246810")

      prompt.submit(scope, StepUpPurpose.START_LOADING) {
        grants.add(it)
        operation.await()
      }
      scope.runCurrent()

      verify(session).stepUp("246810", StepUpPurpose.START_LOADING)
      assertEquals(listOf("grant-1"), grants)
      assertTrue(state()?.isBusy == true)

      operation.complete(Unit)
      scope.runCurrent()
      assertNull(state())
    }

  @Test
  fun `a wrong secret keeps the dialog, with the attempts left`() =
    promptTest {
      answers(refused(UnlockResult.WrongSecret(19, null)))
      type("000000")

      submit()

      assertEquals(ActivationMessage(R.string.unlock_wrong_pin, 19), state()?.message)
      assertEquals("", state()?.pin)
      assertFalse(state()?.isBusy == true)
      assertTrue(grants.isEmpty())
    }

  @Test
  fun `every attempt asks for a new grant`() =
    promptTest {
      answers(refused(UnlockResult.WrongSecret(19, null)), StepUpResult.Granted("grant-2"))
      type("000000")
      submit()
      type("246810")
      submit()

      verify(session, times(2)).stepUp(any(), any())
      assertEquals(listOf("grant-2"), grants)

      prompt.open(scope)
      scope.runCurrent()
      assertEquals("", state()?.pin)
      assertEquals(listOf("grant-2"), grants)
    }

  @Test
  fun `a wait asked by the server is counted down, with the entry off`() =
    promptTest {
      answers(refused(UnlockResult.WrongSecret(15, 30)))
      type("000000")
      submit()

      assertEquals(30, state()?.waitSeconds)
      prompt.onDigit('1')
      assertEquals("", state()?.pin)

      scope.advanceTimeBy(30_001)
      assertEquals(0, state()?.waitSeconds)
      prompt.onDigit('1')
      assertEquals("1", state()?.pin)
    }

  @Test
  fun `an entry during a wait is answered with the wait`() =
    promptTest {
      answers(refused(UnlockResult.Wait(20)))
      type("246810")

      submit()

      assertEquals(20, state()?.waitSeconds)
    }

  @Test
  fun `without a connection the dialog says so`() =
    promptTest {
      answers(refused(UnlockResult.Offline))
      type("246810")

      submit()

      assertEquals(ActivationMessage(R.string.activation_error_offline), state()?.message)
    }

  @Test
  fun `an unexpected answer can be tried again`() =
    promptTest {
      answers(refused(UnlockResult.Failed))
      type("246810")

      submit()

      assertEquals(ActivationMessage(R.string.step_up_failed), state()?.message)
    }

  @Test
  fun `a locked or revoked phone closes the dialog`() =
    promptTest {
      answers(refused(UnlockResult.DeviceLocked), refused(UnlockResult.Deactivated))
      type("246810")
      submit()
      assertNull(state())

      prompt.open(scope)
      scope.runCurrent()
      type("246810")
      submit()
      assertNull(state())
      assertTrue(grants.isEmpty())
    }

  @Test
  fun `cancelling does nothing else`() =
    promptTest {
      type("246810")

      prompt.dismiss()

      assertNull(state())
      verify(session, never()).stepUp(any(), any())
    }

  @Test
  fun `a running action is neither cancelled nor started twice`() =
    promptTest {
      answers(StepUpResult.Granted("grant-1"))
      val operation = CompletableDeferred<Unit>()
      type("246810")
      prompt.submit(scope, StepUpPurpose.START_ROUND) { operation.await() }
      scope.runCurrent()

      submit()
      prompt.dismiss()

      assertTrue(state()?.isBusy == true)
      verify(session, times(1)).stepUp(any(), any())
      operation.complete(Unit)
    }

  @Test
  fun `a PIN that is too short is not sent`() =
    promptTest {
      type("12345")

      submit()

      verify(session, never()).stepUp(any(), any())
      assertEquals("12345", state()?.pin)
    }

  @Test
  fun `a drawn pattern is sent, a too short one is cleared`() =
    promptTest(SecretKind.PATTERN) {
      answers(StepUpResult.Granted("grant-1"))
      prompt.onPatternChange(listOf(1, 2))
      submit()
      assertEquals(emptyList<Int>(), state()?.pattern)
      assertEquals(ActivationMessage(R.string.secret_setup_pattern_too_short), state()?.message)

      prompt.onPatternChange(listOf(1, 2, 3, 5, 7))
      submit()
      verify(session).stepUp("12357", StepUpPurpose.START_ROUND)
    }
}
