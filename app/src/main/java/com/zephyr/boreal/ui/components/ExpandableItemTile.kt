package com.zephyr.boreal.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.zephyr.boreal.ui.theme.BorealColors
import kotlinx.coroutines.delay

private const val ANIMATION_DURATION_MS = 300

/**
 * A list tile with a coloured header that opens and closes its [content]. An expanded tile scrolls
 * itself into view.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExpandableItemTile(
  isExpanded: Boolean,
  headerColor: Color,
  onToggleExpanded: () -> Unit,
  header: @Composable ColumnScope.() -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  val bringIntoViewRequester = remember { BringIntoViewRequester() }

  LaunchedEffect(isExpanded) {
    if (isExpanded) {
      delay(ANIMATION_DURATION_MS.toLong() / 2)
      bringIntoViewRequester.bringIntoView()
    }
  }

  Column(
    modifier =
      modifier
        .bringIntoViewRequester(bringIntoViewRequester)
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 4.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(BorealColors.Neutral),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .background(headerColor)
          .clickable(onClick = onToggleExpanded)
          .padding(16.dp),
      content = header,
    )

    AnimatedVisibility(
      visible = isExpanded,
      enter = expandVertically(animationSpec = tween(ANIMATION_DURATION_MS)),
      exit = shrinkVertically(animationSpec = tween(ANIMATION_DURATION_MS)),
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(8.dp),
        content = content,
      )
    }
  }
}
