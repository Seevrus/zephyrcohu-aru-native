package com.zephyr.boreal.security

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whether the user has to enter the PIN or pattern. Kept in memory only, so every fresh start is
 * locked; a long enough stay in the background locks a running app again.
 */
@Singleton
class AppLock
  @Inject
  constructor(
    private val time: TimeSource,
  ) {
    private val _isLocked = MutableStateFlow(true)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private var backgroundedAt: Long? = null

    fun lock() {
      _isLocked.value = true
    }

    fun unlock() {
      _isLocked.value = false
    }

    fun onBackground() {
      backgroundedAt = time.elapsedMillis()
    }

    fun onForeground() {
      backgroundedAt?.let {
        if (time.elapsedMillis() - it >= IDLE_LIMIT.toMillis()) lock()
      }
      backgroundedAt = null
    }

    private companion object {
      val IDLE_LIMIT: Duration = Duration.ofMinutes(15)
    }
  }
