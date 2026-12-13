package com.zephyr.boreal.ui.screens

import com.zephyr.boreal.network.ConnectivityObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
  private val connectivityObserver: ConnectivityObserver = mock()
  private val testDispatcher = StandardTestDispatcher()
  private val isInternetReachable = MutableStateFlow(true)

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    whenever(connectivityObserver.isInternetReachable).thenReturn(isInternetReachable)
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `the state follows the connection`() =
    runTest(testDispatcher) {
      val viewModel = SettingsViewModel(connectivityObserver)
      assertTrue(viewModel.state.value.isInternetReachable)

      isInternetReachable.value = false
      runCurrent()

      assertFalse(viewModel.state.value.isInternetReachable)
    }
}
