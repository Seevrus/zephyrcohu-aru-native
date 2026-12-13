package com.zephyr.boreal.ui.screens

import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.store.user.ActivationState
import com.zephyr.boreal.store.user.DeviceRecord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AppEntryViewModelTest {
  private val ready =
    DeviceRecord(
      activationState = ActivationState.ACTIVATED,
      secretKind = SecretKind.PIN,
      localVerifier = "value",
      verifierSalt = "salt",
    )

  @Test
  fun `a phone that is not activated goes to the activation`() {
    val requested = DeviceRecord(activationState = ActivationState.REQUESTED)

    assertEquals(AppGate.ACTIVATION, gateFor(DeviceRecord(), isLocked = true))
    assertEquals(AppGate.ACTIVATION, gateFor(requested, isLocked = false))
  }

  @Test
  fun `an activated phone without a secret sets one up`() {
    val record = DeviceRecord(activationState = ActivationState.ACTIVATED)

    assertEquals(AppGate.SECRET_SETUP, gateFor(record, isLocked = true))
  }

  @Test
  fun `a ready phone is open only while unlocked`() {
    assertEquals(AppGate.UNLOCK, gateFor(ready, isLocked = true))
    assertEquals(AppGate.OPEN, gateFor(ready, isLocked = false))
  }
}
