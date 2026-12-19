@file:Suppress("TooManyFunctions")

package com.zephyr.boreal

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.zephyr.boreal.security.AppLock
import com.zephyr.boreal.ui.components.LoadingIndicator
import com.zephyr.boreal.ui.screens.ActivationScreen
import com.zephyr.boreal.ui.screens.AddPartnerScreen
import com.zephyr.boreal.ui.screens.AddPartnerViewModel
import com.zephyr.boreal.ui.screens.AppEntryViewModel
import com.zephyr.boreal.ui.screens.AppGate
import com.zephyr.boreal.ui.screens.AppLockedScreen
import com.zephyr.boreal.ui.screens.DiscountsScreen
import com.zephyr.boreal.ui.screens.DiscountsViewModel
import com.zephyr.boreal.ui.screens.EndErrandScreen
import com.zephyr.boreal.ui.screens.EndErrandViewModel
import com.zephyr.boreal.ui.screens.ErrandsScreen
import com.zephyr.boreal.ui.screens.MainScreen
import com.zephyr.boreal.ui.screens.PrintEndErrandScreen
import com.zephyr.boreal.ui.screens.PrintEndErrandViewModel
import com.zephyr.boreal.ui.screens.PrintSettingsScreen
import com.zephyr.boreal.ui.screens.ReceiptsListScreen
import com.zephyr.boreal.ui.screens.ReviewItemsScreen
import com.zephyr.boreal.ui.screens.ReviewItemsViewModel
import com.zephyr.boreal.ui.screens.ReviewStorageChangesScreen
import com.zephyr.boreal.ui.screens.ReviewStorageChangesViewModel
import com.zephyr.boreal.ui.screens.RoundSettlementScreen
import com.zephyr.boreal.ui.screens.SearchPartnerNavScreen
import com.zephyr.boreal.ui.screens.SearchPartnerNavViewModel
import com.zephyr.boreal.ui.screens.SecretSetupScreen
import com.zephyr.boreal.ui.screens.SelectItemsFromStoreScreen
import com.zephyr.boreal.ui.screens.SelectItemsFromStoreViewModel
import com.zephyr.boreal.ui.screens.SelectItemsScreen
import com.zephyr.boreal.ui.screens.SelectItemsViewModel
import com.zephyr.boreal.ui.screens.SelectOtherItemsScreen
import com.zephyr.boreal.ui.screens.SelectOtherItemsViewModel
import com.zephyr.boreal.ui.screens.SelectPartnerScreen
import com.zephyr.boreal.ui.screens.SelectPartnerViewModel
import com.zephyr.boreal.ui.screens.SelectStoreScreen
import com.zephyr.boreal.ui.screens.SelectStoreViewModel
import com.zephyr.boreal.ui.screens.SettingsScreen
import com.zephyr.boreal.ui.screens.StartErrandScreen
import com.zephyr.boreal.ui.screens.StartErrandViewModel
import com.zephyr.boreal.ui.screens.StockListScreen
import com.zephyr.boreal.ui.screens.StorageSummaryScreen
import com.zephyr.boreal.ui.screens.StorageSummaryViewModel
import com.zephyr.boreal.ui.screens.SummaryScreen
import com.zephyr.boreal.ui.screens.SummaryViewModel
import com.zephyr.boreal.ui.screens.UnlockScreen
import com.zephyr.boreal.ui.theme.BorealColors
import com.zephyr.boreal.ui.theme.BorealTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
  @Inject
  lateinit var appLock: AppLock

  override fun onStart() {
    super.onStart()
    appLock.onForeground()
  }

  override fun onStop() {
    appLock.onBackground()
    super.onStop()
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    installSplashScreen()
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
      navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
    )
    super.onCreate(savedInstanceState)

    setContent {
      BorealTheme {
        BorealApp()
      }
    }
  }
}

@Composable
fun BorealApp(entryViewModel: AppEntryViewModel = hiltViewModel()) {
  Surface(
    modifier = Modifier.fillMaxSize(),
    color = BorealColors.Background,
  ) {
    val navController = rememberNavController()
    val gate by entryViewModel.gate.collectAsState()

    gate?.let { GatedNavHost(navController, it) }
      ?: Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        LoadingIndicator()
      }
  }
}

/** The app, sent wherever [gate] says it has to be before it may be used. */
@Composable
private fun GatedNavHost(
  navController: androidx.navigation.NavHostController,
  gate: AppGate,
) {
  // Saved: the graph must not change under a restored back stack.
  val startDestination = rememberSaveable { startDestinationFor(gate) }
  BorealNavHost(navController = navController, startDestination = startDestination)

  val entry by navController.currentBackStackEntryAsState()
  val route = entry?.destination?.route ?: return

  LaunchedEffect(gate, route) {
    navController.follow(gate, route)
  }

  // A restored screen must not show while the unlock is on its way to the top.
  if (gate == AppGate.UNLOCK && route != "unlock") {
    Surface(modifier = Modifier.fillMaxSize(), color = BorealColors.Background) {}
  }
}

private fun startDestinationFor(gate: AppGate): String =
  when (gate) {
    AppGate.ACTIVATION -> "activation"
    AppGate.SECRET_SETUP -> "secret_setup"
    AppGate.UNLOCK -> "unlock"
    AppGate.OPEN -> "main"
  }

internal fun androidx.navigation.NavHostController.follow(
  gate: AppGate,
  route: String,
) {
  when (gate) {
    AppGate.ACTIVATION -> if (route != "activation") replaceAll("activation")
    // The activation moves on by itself once it has succeeded.
    AppGate.SECRET_SETUP ->
      if (route != "activation" && !route.startsWith("secret_setup")) replaceAll("secret_setup")
    // On top of what is open, so that nothing under it is lost.
    AppGate.UNLOCK -> if (route != "unlock") navigate("unlock") { launchSingleTop = true }
    AppGate.OPEN ->
      if (route == "unlock") {
        if (previousBackStackEntry != null) popBackStack() else replaceAll("main")
      }
  }
}

private fun androidx.navigation.NavHostController.replaceAll(route: String) {
  navigate(route) {
    popUpTo(0) { inclusive = true }
  }
}

@Suppress("LongMethod")
@Composable
fun BorealNavHost(
  navController: androidx.navigation.NavHostController,
  startDestination: String = "main",
) {
  NavHost(navController = navController, startDestination = startDestination) {
    composable("activation") {
      ActivationRoute(navController)
    }
    composable(
      "secret_setup?change={change}",
      arguments =
        listOf(
          navArgument("change") {
            type = NavType.BoolType
            defaultValue = false
          },
        ),
    ) {
      SecretSetupRoute(navController, isChange = it.arguments?.getBoolean("change") == true)
    }
    composable("unlock") {
      UnlockRoute()
    }
    composable("main") {
      MainRoute(navController)
    }
    composable("app_locked") {
      AppLockedRoute(navController)
    }
    composable("settings") {
      SettingsRoute(navController)
    }
    composable("print_settings") {
      PrintSettingsRoute(navController)
    }
    composable("errands") {
      ErrandsRoute(navController)
    }
    composable("receipts") {
      ReceiptsListScreen(
        onReceiptClick = { serialNumber ->
          navController.navigate("receipt_details/$serialNumber")
        },
        onNavigateBack = { navController.popBackStack() },
      )
    }
    composable(
      "receipt_details/{serialNumber}",
      arguments = listOf(navArgument("serialNumber") { type = NavType.IntType }),
    ) {
      ReceiptDetailsRoute(onNavigateBack = { navController.popBackStack() })
    }
    composable("start_errand") {
      StartErrandRoute(navController)
    }
    composable("end_errand") {
      EndErrandRoute(navController)
    }
    composable("round_settlement") {
      RoundSettlementScreen(onNavigateBack = { navController.popBackStack() })
    }
    composable("print_end_errand") {
      PrintEndErrandRoute(navController)
    }
    composable("stock_list") {
      StockListScreen(onNavigateBack = { navController.popBackStack() })
    }
    composable("select_partner") {
      SelectPartnerRoute(navController)
    }
    composable("select_store") {
      val viewModel: SelectStoreViewModel = hiltViewModel()
      SelectStoreScreen(
        viewModel = viewModel,
        onNavigateBack = {
          navController.popBackStack()
        },
        onSuccess = {
          navController.navigate("select_items_from_store") {
            popUpTo("select_store") { inclusive = true }
          }
        },
      )
    }
    composable("select_items_from_store") {
      val viewModel: SelectItemsFromStoreViewModel = hiltViewModel()
      SelectItemsFromStoreScreen(
        viewModel = viewModel,
        onNavigateHome = {
          navController.navigate("main") {
            popUpTo(0) { inclusive = true }
          }
        },
        onNavigateNext = {
          navController.navigate("review_storage_changes")
        },
      )
    }
    composable("review_storage_changes") {
      val viewModel: ReviewStorageChangesViewModel = hiltViewModel()
      ReviewStorageChangesScreen(
        viewModel = viewModel,
        onSaved = {
          navController.navigate("storage_summary") {
            popUpTo("main") { inclusive = false }
          }
        },
        onConflict = {
          navController.navigate("select_items_from_store") {
            popUpTo("main") { inclusive = false }
          }
        },
        onNavigateHome = {
          navController.popBackStack("main", inclusive = false)
        },
        onNavigateBack = { navController.popBackStack() },
      )
    }
    composable("storage_summary") {
      val viewModel: StorageSummaryViewModel = hiltViewModel()
      StorageSummaryScreen(
        viewModel = viewModel,
        onNavigateHome = {
          navController.navigate("main") {
            popUpTo(0) { inclusive = true }
          }
        },
      )
    }
    composable("search_partner_nav") {
      SearchPartnerNavRoute(navController)
    }
    composable(
      "add_partner?taxNumber={taxNumber}&selectedIndex={selectedIndex}",
      arguments =
        listOf(
          navArgument("taxNumber") {
            type = NavType.StringType
            nullable = true
            defaultValue = null
          },
          navArgument("selectedIndex") {
            type = NavType.IntType
            defaultValue = -1
          },
        ),
    ) {
      AddPartnerRoute(navController)
    }
    composable("select_items") {
      SelectItemsRoute(navController)
    }
    composable("review_items") {
      ReviewItemsRoute(navController)
    }
    composable(
      "summary/{serialNumber}",
      arguments = listOf(navArgument("serialNumber") { type = NavType.IntType }),
    ) {
      SummaryRoute(navController)
    }
    composable("select_other_items") {
      SelectOtherItemsRoute(navController)
    }
    composable(
      "discounts/{itemId}/{expirationId}",
      arguments =
        listOf(
          navArgument("itemId") { type = NavType.IntType },
          navArgument("expirationId") { type = NavType.IntType },
        ),
    ) {
      DiscountsRoute(navController)
    }
  }
}

@Composable
private fun MainRoute(navController: androidx.navigation.NavHostController) {
  MainScreen(
    onNavigateToAppLocked = {
      navController.navigate("app_locked") {
        popUpTo(0) { inclusive = true }
      }
    },
    onNavigateToSettings = {
      navController.navigate("settings")
    },
    onNavigateToErrands = {
      navController.navigate("errands")
    },
    onNavigateToSelectPartner = {
      navController.navigate("select_partner")
    },
    onNavigateToReviewItems = {
      navController.navigate("review_items")
    },
    onNavigateToReceiptsList = {
      navController.navigate("receipts")
    },
    onNavigateToSelectStore = {
      navController.navigate("select_store")
    },
    onNavigateToSelectItemsFromStore = {
      navController.navigate("select_items_from_store")
    },
    onNavigateToStorageSummary = {
      navController.navigate("storage_summary")
    },
    onNavigateToReviewStorageChanges = {
      navController.navigate("review_storage_changes")
    },
    onNavigateToStockList = {
      navController.navigate("stock_list")
    },
  )
}

@Composable
private fun ActivationRoute(navController: androidx.navigation.NavHostController) {
  ActivationScreen(
    onActivated = {
      navController.navigate("secret_setup") {
        popUpTo(0) { inclusive = true }
      }
    },
  )
}

@Composable
private fun SecretSetupRoute(
  navController: androidx.navigation.NavHostController,
  isChange: Boolean,
) {
  SecretSetupScreen(
    onDone = {
      if (isChange) {
        navController.popBackStack()
      } else {
        navController.navigate("main") {
          popUpTo(0) { inclusive = true }
        }
      }
    },
    onRestartActivation = {
      navController.navigate("activation") {
        popUpTo(0) { inclusive = true }
      }
    },
    onNavigateBack = { navController.popBackStack() },
  )
}

@Composable
private fun UnlockRoute() {
  val activity = LocalContext.current as? Activity
  // Going back must not reveal what is behind the lock.
  BackHandler { activity?.moveTaskToBack(true) }
  UnlockScreen()
}

@Composable
private fun AppLockedRoute(navController: androidx.navigation.NavHostController) {
  AppLockedScreen(
    onNavigateToMain = {
      navController.navigate("main") {
        popUpTo(0) { inclusive = true }
      }
    },
    onNavigateToSettings = {
      navController.navigate("settings")
    },
  )
}

@Composable
private fun SettingsRoute(navController: androidx.navigation.NavHostController) {
  SettingsScreen(
    onNavigateToPrintSettings = {
      navController.navigate("print_settings")
    },
    onNavigateToChangeSecret = {
      navController.navigate("secret_setup?change=true")
    },
    onNavigateBack = { navController.popBackStack() },
  )
}

@Composable
private fun PrintSettingsRoute(navController: androidx.navigation.NavHostController) {
  PrintSettingsScreen(
    onNavigateBack = {
      navController.popBackStack()
    },
  )
}

@Composable
private fun ErrandsRoute(navController: androidx.navigation.NavHostController) {
  ErrandsScreen(
    onNavigateBack = {
      navController.popBackStack()
    },
    onNavigateToStartErrand = {
      navController.navigate("start_errand")
    },
    onNavigateToEndErrand = {
      navController.navigate("end_errand")
    },
    onNavigateToSettlement = {
      navController.navigate("round_settlement")
    },
  )
}

@Composable
private fun StartErrandRoute(navController: androidx.navigation.NavHostController) {
  val viewModel: StartErrandViewModel = hiltViewModel()
  StartErrandScreen(
    viewModel = viewModel,
    onSuccess = {
      navController.navigate("main") {
        popUpTo(0) { inclusive = true }
      }
    },
    onNavigateBack = { navController.popBackStack() },
  )
}

@Composable
private fun EndErrandRoute(navController: androidx.navigation.NavHostController) {
  val viewModel: EndErrandViewModel = hiltViewModel()
  EndErrandScreen(
    viewModel = viewModel,
    onNavigateBack = {
      navController.popBackStack()
    },
    onSuccess = {
      navController.navigate("print_end_errand") {
        popUpTo("main") { inclusive = false }
      }
    },
  )
}

@Composable
private fun PrintEndErrandRoute(navController: androidx.navigation.NavHostController) {
  val viewModel: PrintEndErrandViewModel = hiltViewModel()
  PrintEndErrandScreen(
    viewModel = viewModel,
    onNavigateHome = {
      navController.navigate("main") {
        popUpTo(0) { inclusive = true }
      }
    },
  )
}

@Composable
private fun SelectPartnerRoute(navController: androidx.navigation.NavHostController) {
  val viewModel: SelectPartnerViewModel = hiltViewModel()
  SelectPartnerScreen(
    viewModel = viewModel,
    onNavigateNext = {
      navController.navigate("select_items") {
        popUpTo("select_partner") { inclusive = true }
      }
    },
    onNavigateToAddPartner = { isOnline ->
      if (isOnline) {
        navController.navigate("search_partner_nav")
      } else {
        navController.navigate("add_partner")
      }
    },
    onNavigateBack = { navController.popBackStack() },
  )
}

@Composable
private fun SearchPartnerNavRoute(navController: androidx.navigation.NavHostController) {
  val viewModel: SearchPartnerNavViewModel = hiltViewModel()
  SearchPartnerNavScreen(
    viewModel = viewModel,
    onNavigateToAddPartner = { taxNumber, selectedIndex ->
      navController.navigate(
        "add_partner?taxNumber=${Uri.encode(taxNumber)}&selectedIndex=$selectedIndex",
      )
    },
    onNavigateToManualEntry = {
      navController.navigate("add_partner")
    },
    onNavigateBack = { navController.popBackStack() },
  )
}

@Composable
private fun AddPartnerRoute(navController: androidx.navigation.NavHostController) {
  val viewModel: AddPartnerViewModel = hiltViewModel()
  AddPartnerScreen(
    viewModel = viewModel,
    onNavigateToSelectItems = {
      navController.navigate("select_items") {
        popUpTo("main") { inclusive = false }
      }
    },
    onNavigateBack = { navController.popBackStack() },
  )
}

@Composable
private fun ReviewItemsRoute(navController: androidx.navigation.NavHostController) {
  val viewModel: ReviewItemsViewModel = hiltViewModel()
  ReviewItemsScreen(
    viewModel = viewModel,
    onNavigateHome = {
      navController.navigate("main") {
        popUpTo(0) { inclusive = true }
      }
    },
    onNavigateToOtherItems = {
      navController.navigate("select_other_items")
    },
    onNavigateToDiscounts = { itemId, expirationId ->
      navController.navigate("discounts/$itemId/$expirationId")
    },
    onNavigateToSummary = { serialNumber ->
      navController.navigate("summary/$serialNumber") {
        popUpTo(0) { inclusive = true }
      }
    },
    onNavigateBack = { navController.popBackStack() },
  )
}

@Composable
private fun SummaryRoute(navController: androidx.navigation.NavHostController) {
  val viewModel: SummaryViewModel = hiltViewModel()
  SummaryScreen(
    viewModel = viewModel,
    onNavigateHome = {
      navController.navigate("main") {
        popUpTo(0) { inclusive = true }
      }
    },
  )
}

@Composable
private fun DiscountsRoute(navController: androidx.navigation.NavHostController) {
  val viewModel: DiscountsViewModel = hiltViewModel()
  DiscountsScreen(
    viewModel = viewModel,
    onNavigateBack = { navController.popBackStack() },
  )
}

@Composable
private fun SelectItemsRoute(navController: androidx.navigation.NavHostController) {
  val viewModel: SelectItemsViewModel = hiltViewModel()
  SelectItemsScreen(
    viewModel = viewModel,
    onNavigateHome = {
      navController.navigate("main") {
        popUpTo(0) { inclusive = true }
      }
    },
    onNavigateNext = {
      navController.navigate("review_items")
    },
  )
}

@Composable
private fun SelectOtherItemsRoute(navController: androidx.navigation.NavHostController) {
  val viewModel: SelectOtherItemsViewModel = hiltViewModel()
  SelectOtherItemsScreen(
    viewModel = viewModel,
    onNavigateBack = { navController.popBackStack() },
  )
}
