package com.zephyr.boreal.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zephyr.boreal.ui.theme.BorealColors
import com.zephyr.boreal.ui.theme.BorealFontSizes
import com.zephyr.boreal.ui.theme.NunitoSansFamily

/** Two or more choices side by side; a disabled one is greyed out and does nothing. */
@Composable
fun <T> BorealToggle(
  options: List<ToggleOption<T>>,
  selected: T,
  onSelect: (T) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().selectableGroup(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    options.forEach { option ->
      val color =
        when {
          !option.isEnabled -> BorealColors.Disabled
          option.value == selected -> BorealColors.Ok
          else -> BorealColors.Neutral
        }
      Surface(
        selected = option.value == selected,
        onClick = { onSelect(option.value) },
        enabled = option.isEnabled,
        shape = RoundedCornerShape(8.dp),
        color = color,
        modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
      ) {
        Box(modifier = Modifier.height(44.dp), contentAlignment = Alignment.Center) {
          Text(
            text = option.label,
            color = BorealColors.White,
            fontFamily = NunitoSansFamily,
            fontSize = BorealFontSizes.Input,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}
