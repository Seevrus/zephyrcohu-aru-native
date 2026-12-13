package com.zephyr.boreal

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.zephyr.boreal.domain.model.SecretKind
import com.zephyr.boreal.security.AndroidKeystoreDeviceKeyManager
import com.zephyr.boreal.security.LocalVerifier
import com.zephyr.boreal.store.core.ApplicationScope
import com.zephyr.boreal.store.core.StoreModule
import com.zephyr.boreal.store.user.StoredToken
import com.zephyr.boreal.store.user.UserSessionStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.UninstallModules
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Where the app opens depends on the activation record, so the tests start from a record of their
 * own (a throw-away DataStore) instead of whatever this device happens to hold.
 */
@HiltAndroidTest
@UninstallModules(StoreModule::class)
class MainActivityTest {
  @Module
  @InstallIn(SingletonComponent::class)
  object TestStoreModule {
    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Provides
    @Singleton
    fun provideDataStore(
      @ApplicationContext context: Context,
      @ApplicationScope scope: CoroutineScope,
    ): DataStore<Preferences> =
      PreferenceDataStoreFactory.create(scope = scope) {
        File(context.cacheDir, "main_activity_test_${System.nanoTime()}.preferences_pb")
      }
  }

  private val hiltRule = HiltAndroidRule(this)
  private val composeTestRule = createEmptyComposeRule()

  @get:Rule
  val ruleChain: RuleChain = RuleChain.outerRule(hiltRule).around(composeTestRule)

  @Inject
  lateinit var sessionStore: UserSessionStore

  private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

  @Test
  fun aPhoneThatWasNeverActivatedOpensOnTheActivation() {
    hiltRule.inject()

    ActivityScenario.launch(MainActivity::class.java).use {
      composeTestRule.onNodeWithText(context.getString(R.string.activation_title)).assertIsDisplayed()
    }
  }

  private fun enter(pin: String) {
    pin.forEach { composeTestRule.onNodeWithTag("pin_key_$it").performScrollTo().performClick() }
    composeTestRule.onNodeWithTag("unlock_submit").performScrollTo().performClick()
  }

  @Test
  fun anActivatedPhoneWithASecretIsUnlockedWithThePin() {
    hiltRule.inject()
    val verifier = LocalVerifier(AndroidKeystoreDeviceKeyManager()).create("246810")
    runBlocking {
      sessionStore.recordActivated(StoredToken("token", "2099-01-01T00:00:00Z"), Instant.now().toString())
      sessionStore.recordSecret(SecretKind.PIN, verifier.value, verifier.salt)
    }
    val mainTitle = context.getString(R.string.screen_main_title)

    ActivityScenario.launch(MainActivity::class.java).use {
      composeTestRule.waitUntil(WAIT_MS) {
        composeTestRule.onAllNodesWithTag("unlock_submit").fetchSemanticsNodes().isNotEmpty()
      }
      composeTestRule.onNodeWithText(mainTitle).assertDoesNotExist()

      enter("000000")
      composeTestRule
        .onNodeWithText(context.getString(R.string.unlock_wrong_pin, 19))
        .performScrollTo()
        .assertIsDisplayed()

      enter("246810")
      composeTestRule.waitUntil(WAIT_MS) {
        composeTestRule.onAllNodesWithText(mainTitle).fetchSemanticsNodes().isNotEmpty()
      }
    }
  }

  @Test
  fun anActivatedPhoneWithoutASecretOpensTheSecretSetup() {
    hiltRule.inject()
    runBlocking {
      sessionStore.recordActivated(StoredToken("token", "2099-01-01T00:00:00Z"), "2026-12-12T19:13:29Z")
    }

    ActivityScenario.launch(MainActivity::class.java).use {
      composeTestRule.onNodeWithText(context.getString(R.string.secret_setup_title)).assertIsDisplayed()
    }
  }

  private companion object {
    const val WAIT_MS = 10_000L
  }
}
