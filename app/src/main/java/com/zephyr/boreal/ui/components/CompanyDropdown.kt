package com.zephyr.boreal.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.zephyr.boreal.R

/** The companies a user can belong to, by company code. Shared by the login and activation forms. */
@Composable
fun CompanyDropdown(
  selectedKey: String?,
  onSelect: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  BorealDropdown(
    label = stringResource(R.string.login_company_label),
    data =
      listOf(
        DropdownItem("002", stringResource(R.string.company_akro_bekes)),
        DropdownItem("001", stringResource(R.string.company_hunland_walnut)),
        DropdownItem("003", stringResource(R.string.company_teszt_ceg)),
      ),
    selectedKey = selectedKey,
    onSelect = onSelect,
    modifier = modifier,
  )
}
