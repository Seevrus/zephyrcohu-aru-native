package com.zephyr.boreal.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.zephyr.boreal.R
import com.zephyr.boreal.ui.components.BorealTile
import com.zephyr.boreal.ui.components.BorealTopAppBar
import com.zephyr.boreal.ui.components.InfoCard
import com.zephyr.boreal.ui.components.TileVariant
import com.zephyr.boreal.ui.theme.BorealColors

@Composable
fun SettingsScreen(
  modifier: Modifier = Modifier,
  onNavigateToChangeSecret: () -> Unit = {},
  onNavigateToPrintSettings: () -> Unit = {},
  onNavigateBack: (() -> Unit)? = null,
  viewModel: SettingsViewModel = hiltViewModel(),
) {
  val state by viewModel.state.collectAsState()

  SettingsScreenContent(
    isInternetReachable = state.isInternetReachable,
    onNavigateToChangeSecret = onNavigateToChangeSecret,
    onNavigateToPrintSettings = onNavigateToPrintSettings,
    onNavigateBack = onNavigateBack,
    modifier = modifier,
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreenContent(
  isInternetReachable: Boolean,
  modifier: Modifier = Modifier,
  onNavigateToChangeSecret: () -> Unit = {},
  onNavigateToPrintSettings: () -> Unit = {},
  onNavigateBack: (() -> Unit)? = null,
) {
  Scaffold(
    modifier = modifier,
    topBar = {
      BorealTopAppBar(
        title = stringResource(R.string.screen_settings_title),
        onNavigateBack = onNavigateBack,
      )
    },
    containerColor = BorealColors.Background,
  ) { innerPadding ->
    LazyColumn(
      contentPadding = PaddingValues(16.dp),
      modifier = Modifier.padding(innerPadding).fillMaxSize(),
    ) {
      if (!isInternetReachable) {
        item {
          InfoCard(
            message = stringResource(R.string.offline_warning),
            modifier = Modifier.padding(bottom = 16.dp),
          )
        }
      }

      // Changing the PIN or pattern is checked by the server, so it needs a connection.
      item {
        BorealTile(
          title = stringResource(R.string.tile_change_secret),
          variant = if (isInternetReachable) TileVariant.NEUTRAL else TileVariant.DISABLED,
          modifier = Modifier.padding(bottom = 16.dp),
          onClick = { if (isInternetReachable) onNavigateToChangeSecret() },
        )
      }
      item {
        BorealTile(
          title = stringResource(R.string.tile_print_settings),
          variant = TileVariant.NEUTRAL,
          modifier = Modifier.padding(bottom = 16.dp),
          onClick = onNavigateToPrintSettings,
        )
      }
    }
  }
}
