package com.zephyr.boreal

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.zephyr.boreal.domain.model.SecretKind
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

  @Test
  fun anActivatedPhoneWithASecretOpensTheMainScreen() {
    hiltRule.inject()
    runBlocking {
      sessionStore.recordActivated(StoredToken("token", false, "2099-01-01T00:00:00Z"), "2026-12-12T19:13:29Z")
      sessionStore.recordSecret(SecretKind.PIN, "verifier", "salt")
    }

    ActivityScenario.launch(MainActivity::class.java).use {
      composeTestRule.onNodeWithText(context.getString(R.string.screen_main_title)).assertIsDisplayed()
    }
  }

  @Test
  fun anActivatedPhoneWithoutASecretOpensTheSecretSetup() {
    hiltRule.inject()
    runBlocking {
      sessionStore.recordActivated(StoredToken("token", false, "2099-01-01T00:00:00Z"), "2026-12-12T19:13:29Z")
    }

    ActivityScenario.launch(MainActivity::class.java).use {
      composeTestRule.onNodeWithText(context.getString(R.string.secret_setup_title)).assertIsDisplayed()
    }
  }
}
