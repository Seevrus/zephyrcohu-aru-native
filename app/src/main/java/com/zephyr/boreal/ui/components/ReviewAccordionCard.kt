package com.zephyr.boreal.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zephyr.boreal.ui.theme.BorealColors
import com.zephyr.boreal.ui.theme.BorealFontSizes
import com.zephyr.boreal.ui.theme.NunitoSansFamily
import kotlinx.coroutines.delay

private const val ANIMATION_DURATION_MS = 300

/**
 * The card of the review screens: a header strip with the [title] (and the [trailingTitle], e.g. an
 * expiration), a divider, the [summary] that is always visible and the [expandedContent] a tap on the
 * header shows. The outer spacing is left to the caller through [modifier].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReviewAccordionCard(
  title: String,
  isExpanded: Boolean,
  onHeaderClick: () -> Unit,
  summary: @Composable ColumnScope.() -> Unit,
  expandedContent: @Composable ColumnScope.() -> Unit,
  modifier: Modifier = Modifier,
  trailingTitle: String? = null,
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
        .clip(RoundedCornerShape(8.dp))
        .background(BorealColors.Neutral),
  ) {
    ReviewAccordionHeader(
      title = title,
      trailingTitle = trailingTitle,
      headerColor = if (isExpanded) BorealColors.Ok else BorealColors.Neutral,
      onHeaderClick = onHeaderClick,
    )

    HorizontalDivider(color = Color.White, thickness = 1.dp)

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), content = summary)

    AnimatedVisibility(
      visible = isExpanded,
      enter = expandVertically(animationSpec = tween(ANIMATION_DURATION_MS)),
      exit = shrinkVertically(animationSpec = tween(ANIMATION_DURATION_MS)),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        content = expandedContent,
      )
    }
  }
}

@Composable
private fun ReviewAccordionHeader(
  title: String,
  trailingTitle: String?,
  headerColor: Color,
  onHeaderClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .background(headerColor)
        .clickable(onClick = onHeaderClick)
        .padding(16.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleLarge,
      color = BorealColors.White,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.weight(1f),
    )
    if (trailingTitle != null) {
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = trailingTitle,
        style = MaterialTheme.typography.titleLarge,
        color = BorealColors.White,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

/** A label on the left, its value on the right, as in the lines of the review cards. */
@Composable
fun ReviewRow(
  label: String,
  value: String,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = label,
      color = BorealColors.White,
      fontFamily = NunitoSansFamily,
      fontSize = BorealFontSizes.Input,
      fontWeight = FontWeight.Bold,
    )
    Text(
      text = value,
      color = BorealColors.White,
      fontFamily = NunitoSansFamily,
      fontSize = BorealFontSizes.Input,
    )
  }
}
