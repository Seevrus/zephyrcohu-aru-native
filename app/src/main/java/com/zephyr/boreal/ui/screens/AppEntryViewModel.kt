package com.zephyr.boreal.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zephyr.boreal.store.user.ActivationState
import com.zephyr.boreal.store.user.DeviceRecord
import com.zephyr.boreal.store.user.UserSessionStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Where the app opens: the activation, the first secret, or the app itself. */
fun startDestinationFor(device: DeviceRecord): String =
  when {
    device.activationState != ActivationState.ACTIVATED -> "activation"
    !device.hasSecret -> "secret_setup"
    else -> "main"
  }

@HiltViewModel
class AppEntryViewModel
  @Inject
  constructor(
    sessionStore: UserSessionStore,
  ) : ViewModel() {
    /** Null until the stored record has been read. */
    val startDestination: StateFlow<String?> =
      flow { emit(startDestinationFor(sessionStore.currentState().device)) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
  }
