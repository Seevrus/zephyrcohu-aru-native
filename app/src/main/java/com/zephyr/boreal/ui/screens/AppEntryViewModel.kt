package com.zephyr.boreal.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zephyr.boreal.data.repository.SessionRepository
import com.zephyr.boreal.network.ConnectivityObserver
import com.zephyr.boreal.security.AppLock
import com.zephyr.boreal.store.user.ActivationState
import com.zephyr.boreal.store.user.DeviceRecord
import com.zephyr.boreal.store.user.UserSessionStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What has to happen before the user may use the app. */
enum class AppGate {
  ACTIVATION,
  SECRET_SETUP,
  UNLOCK,
  OPEN,
}

fun gateFor(
  device: DeviceRecord,
  isLocked: Boolean,
): AppGate =
  when {
    device.activationState != ActivationState.ACTIVATED -> AppGate.ACTIVATION
    !device.hasSecret -> AppGate.SECRET_SETUP
    isLocked -> AppGate.UNLOCK
    else -> AppGate.OPEN
  }

@HiltViewModel
class AppEntryViewModel
  @Inject
  constructor(
    sessionStore: UserSessionStore,
    appLock: AppLock,
    connectivityObserver: ConnectivityObserver,
    session: SessionRepository,
  ) : ViewModel() {
    /** Null until the stored record has been read. */
    val gate: StateFlow<AppGate?> =
      combine(sessionStore.deviceRecords, appLock.isLocked, ::gateFor)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
      // Unlocks made offline are reported once the app is open and there is a connection.
      viewModelScope.launch {
        combine(gate, connectivityObserver.isInternetReachable) { gate, isOnline -> gate == AppGate.OPEN && isOnline }
          .distinctUntilChanged()
          .collect { canReport ->
            if (canReport) session.flushOfflineUnlocks()
          }
      }
    }
  }
