package com.zephyr.boreal

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.platform.app.InstrumentationRegistry
import com.zephyr.boreal.ui.screens.AppGate
import com.zephyr.boreal.ui.screens.AppLockedScreenContent
import com.zephyr.boreal.ui.screens.MainScreenContent
import com.zephyr.boreal.ui.screens.MainScreenUiState
import com.zephyr.boreal.ui.theme.BorealTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NavigationTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var navController: NavController

  private fun follow(gate: AppGate) {
    val controller = navController as androidx.navigation.NavHostController
    controller.follow(gate, checkNotNull(controller.currentDestination?.route))
  }

  @Test
  fun navigationReplacement_fromAppLockedToMain_clearsBackstack() {
    composeTestRule.setContent {
      BorealTheme {
        Surface {
          navController = rememberNavController()
          NavHost(
            navController = navController as androidx.navigation.NavHostController,
            startDestination = "app_locked",
          ) {
            composable("app_locked") {
              AppLockedScreenContent(
                userName = "Test",
                canUseApp = true, // Should trigger navigation immediately
                onNavigateToMain = {
                  navController.navigate("main") {
                    popUpTo(0) { inclusive = true }
                  }
                },
                onNavigateToSettings = {},
              )
            }
            composable("main") {
              Box {}
            }
          }
        }
      }
    }

    composeTestRule.waitForIdle()

    // Assert that we are on "main" and backstack is empty (current route is the only one)
    composeTestRule.runOnIdle {
      assertEquals("main", navController.currentDestination?.route)
      assert(navController.previousBackStackEntry == null)
    }
  }

  @Test
  fun navigationReplacement_fromMainToAppLocked_clearsBackstack() {
    composeTestRule.setContent {
      BorealTheme {
        Surface {
          navController = rememberNavController()
          NavHost(navController = navController as androidx.navigation.NavHostController, startDestination = "main") {
            composable("main") {
              MainScreenContent(
                uiState =
                  MainScreenUiState(
                    isReady = true,
                    canUseApp = false, // Should trigger navigation immediately
                    isInternetReachable = true,
                  ),
                onNavigateToAppLocked = {
                  navController.navigate("app_locked") {
                    popUpTo(0) { inclusive = true }
                  }
                },
                onNavigateToSettings = {},
                onTileClick = {},
                onDismissAlert = {},
                onDismissUpdateAlert = {},
              )
            }
            composable("app_locked") {
              Box {}
            }
          }
        }
      }
    }

    composeTestRule.waitForIdle()

    // Assert that we are on "app_locked" and backstack is empty
    composeTestRule.runOnIdle {
      assertEquals("app_locked", navController.currentDestination?.route)
      assert(navController.previousBackStackEntry == null)
    }
  }

  @Test
  fun locking_putsTheUnlockOnTop_andUnlockingReturnsThere() {
    composeTestRule.setContent {
      BorealTheme {
        Surface {
          navController = rememberNavController()
          NavHost(navController = navController as androidx.navigation.NavHostController, startDestination = "main") {
            composable("main") { Box {} }
            composable("receipts") { Box {} }
            composable("unlock") { Box {} }
          }
        }
      }
    }

    composeTestRule.runOnIdle { navController.navigate("receipts") }

    composeTestRule.runOnIdle { follow(AppGate.UNLOCK) }
    composeTestRule.runOnIdle { assertEquals("unlock", navController.currentDestination?.route) }

    composeTestRule.runOnIdle { follow(AppGate.OPEN) }
    composeTestRule.runOnIdle {
      assertEquals("receipts", navController.currentDestination?.route)
      assertEquals("main", navController.previousBackStackEntry?.destination?.route)
    }
  }

  @Test
  fun unlockingAtStartUp_replacesTheUnlockWithMain() {
    composeTestRule.setContent {
      BorealTheme {
        Surface {
          navController = rememberNavController()
          NavHost(navController = navController as androidx.navigation.NavHostController, startDestination = "unlock") {
            composable("main") { Box {} }
            composable("unlock") { Box {} }
          }
        }
      }
    }

    composeTestRule.runOnIdle { follow(AppGate.OPEN) }

    composeTestRule.runOnIdle {
      assertEquals("main", navController.currentDestination?.route)
      assert(navController.previousBackStackEntry == null)
    }
  }

  @Test
  fun navigation_fromMainToSettings() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val settingsDescription = context.getString(R.string.settings_icon_description)

    composeTestRule.setContent {
      BorealTheme {
        Surface {
          navController = rememberNavController()
          NavHost(navController = navController as androidx.navigation.NavHostController, startDestination = "main") {
            composable("main") {
              MainScreenContent(
                uiState =
                  MainScreenUiState(
                    isReady = true,
                    canUseApp = true,
                    isInternetReachable = true,
                  ),
                onNavigateToAppLocked = {},
                onNavigateToSettings = {
                  navController.navigate("settings")
                },
                onTileClick = {},
                onDismissAlert = {},
                onDismissUpdateAlert = {},
              )
            }
            composable("settings") {
              Box {}
            }
          }
        }
      }
    }

    composeTestRule.onNodeWithContentDescription(settingsDescription).performClick()

    composeTestRule.runOnIdle {
      assertEquals("settings", navController.currentDestination?.route)
    }
  }

  @Test
  fun navigation_fromAppLockedToSettings() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val settingsDescription = context.getString(R.string.settings_icon_description)

    composeTestRule.setContent {
      BorealTheme {
        Surface {
          navController = rememberNavController()
          NavHost(
            navController = navController as androidx.navigation.NavHostController,
            startDestination = "app_locked",
          ) {
            composable("app_locked") {
              AppLockedScreenContent(
                userName = "Test",
                canUseApp = false,
                onNavigateToMain = {},
                onNavigateToSettings = {
                  navController.navigate("settings")
                },
              )
            }
            composable("settings") {
              Box {}
            }
          }
        }
      }
    }

    composeTestRule.onNodeWithContentDescription(settingsDescription).performClick()

    composeTestRule.runOnIdle {
      assertEquals("settings", navController.currentDestination?.route)
    }
  }

  @Test
  fun navigation_fromSettingsToTheSecretChange() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val changeTileTitle = context.getString(R.string.tile_change_secret)

    composeTestRule.setContent {
      BorealTheme {
        Surface {
          navController = rememberNavController()
          NavHost(
            navController = navController as androidx.navigation.NavHostController,
            startDestination = "settings",
          ) {
            composable("settings") {
              com.zephyr.boreal.ui.screens.SettingsScreenContent(
                isInternetReachable = true,
                onNavigateToChangeSecret = {
                  navController.navigate("secret_setup")
                },
              )
            }
            composable("secret_setup") { Box {} }
          }
        }
      }
    }

    composeTestRule.onNodeWithText(changeTileTitle).performClick()

    composeTestRule.runOnIdle {
      assertEquals("secret_setup", navController.currentDestination?.route)
    }
  }
}
