package com.zephyr.boreal.ui.screens

import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.store.user.ActivationState
import com.zephyr.boreal.store.user.DeviceRecord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class StartDestinationTest {
  @Test
  fun `a fresh install opens on the activation`() {
    assertEquals("activation", startDestinationFor(DeviceRecord()))
  }

  @Test
  fun `a pending request opens on the activation, at its code`() {
    assertEquals("activation", startDestinationFor(DeviceRecord(activationState = ActivationState.REQUESTED)))
  }

  @Test
  fun `an activated phone without a secret opens on the secret setup`() {
    assertEquals("secret_setup", startDestinationFor(DeviceRecord(activationState = ActivationState.ACTIVATED)))
  }

  @Test
  fun `an activated phone with a secret opens the app`() {
    val device =
      DeviceRecord(
        activationState = ActivationState.ACTIVATED,
        secretKind = SecretKind.PIN,
        localVerifier = "verifier",
        verifierSalt = "salt",
      )

    assertEquals("main", startDestinationFor(device))
  }
}
