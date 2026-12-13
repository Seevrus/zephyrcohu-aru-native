package com.zephyr.boreal.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zephyr.boreal.network.ConnectivityObserver
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class SettingsState(
  val isInternetReachable: Boolean = true,
)

@HiltViewModel
class SettingsViewModel
  @Inject
  constructor(
    connectivityObserver: ConnectivityObserver,
  ) : ViewModel() {
    val state: StateFlow<SettingsState> =
      connectivityObserver.isInternetReachable
        .map(::SettingsState)
        .stateIn(
          viewModelScope,
          SharingStarted.Eagerly,
          SettingsState(connectivityObserver.isInternetReachable.value),
        )
  }
