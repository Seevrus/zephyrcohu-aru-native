package com.zephyr.boreal.ui.components

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zephyr.boreal.R
import com.zephyr.boreal.ui.theme.BorealColors
import com.zephyr.boreal.ui.theme.BorealFontSizes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BorealTopAppBar(
  title: String,
  modifier: Modifier = Modifier,
  onNavigateBack: (() -> Unit)? = null,
  navigationIcon: @Composable () -> Unit = {},
  actions: @Composable RowScope.() -> Unit = {},
) {
  CenterAlignedTopAppBar(
    modifier = modifier,
    colors =
      TopAppBarDefaults.topAppBarColors(
        containerColor = BorealColors.Neutral,
        titleContentColor = BorealColors.White,
      ),
    title = {
      Text(
        text = title,
        fontSize = BorealFontSizes.Title,
        fontWeight = FontWeight.Bold,
      )
    },
    navigationIcon = {
      if (onNavigateBack != null) {
        IconButton(onClick = onNavigateBack) {
          Icon(
            painter = painterResource(id = R.drawable.arrow_back),
            contentDescription = stringResource(R.string.navigation_back_description),
            tint = BorealColors.White,
            modifier = Modifier.size(32.dp),
          )
        }
      } else {
        navigationIcon()
      }
    },
    actions = actions,
  )
}

@Composable
fun SettingsButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  IconButton(
    onClick = onClick,
    modifier = modifier,
  ) {
    Icon(
      painter = painterResource(id = R.drawable.settings_icon),
      contentDescription = stringResource(R.string.settings_icon_description),
      tint = BorealColors.White,
    )
  }
}
