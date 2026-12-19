package com.zephyr.boreal.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zephyr.boreal.R
import com.zephyr.boreal.ui.theme.BorealColors

/** Scanning on a screen of its own, over the item lists: the code read is shown and then accepted. */
@Composable
fun BarcodeScanScreen(
  onAccept: (String) -> Unit,
  onCancel: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var scannedBarcode by remember { mutableStateOf<String?>(null) }

  Scaffold(
    modifier = modifier,
    topBar = { BorealTopAppBar(title = stringResource(R.string.scanner_title)) },
    containerColor = BorealColors.Background,
  ) { paddingValues ->
    Column(
      modifier = Modifier.fillMaxSize().padding(paddingValues),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(350.dp)
            .padding(horizontal = 24.dp, vertical = 30.dp)
            .clip(RoundedCornerShape(8.dp)),
      ) {
        BarcodeScanner(onBarcodeScanned = { scannedBarcode = it }, modifier = Modifier.fillMaxSize())
      }

      scannedBarcode?.let { barcode -> ScannedBarcode(barcode, onAccept = { onAccept(barcode) }) }

      BorealButton(
        text = stringResource(R.string.dialog_cancel),
        variant = ButtonVariant.NEUTRAL,
        modifier = Modifier.padding(horizontal = 32.dp),
        onClick = onCancel,
      )
    }
  }
}

@Composable
private fun ScannedBarcode(
  barcode: String,
  onAccept: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 20.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = stringResource(R.string.scanner_scanned_code),
      color = Color.White,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
    )
    Text(text = barcode, color = Color.White, style = MaterialTheme.typography.bodyMedium)
    Spacer(modifier = Modifier.height(20.dp))
    BorealButton(
      text = stringResource(R.string.scanner_accept_and_back),
      variant = ButtonVariant.WARNING,
      onClick = onAccept,
    )
  }
}
