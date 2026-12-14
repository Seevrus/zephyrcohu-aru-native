package com.zephyr.boreal.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zephyr.boreal.R
import com.zephyr.boreal.ui.theme.BorealColors
import com.zephyr.boreal.ui.theme.BorealFontSizes
import com.zephyr.boreal.ui.theme.NunitoSansFamily

/**
 * Where the server mails a receipt. It says "is sent to" rather than "was sent": the server mails on
 * a schedule and the app never learns the outcome.
 */
@Composable
fun ReceiptEmailLine(
  email: String?,
  modifier: Modifier = Modifier,
) {
  Text(
    text =
      if (email == null) {
        stringResource(R.string.receipt_email_not_sent)
      } else {
        stringResource(R.string.receipt_email_sent_to, email)
      },
    color = BorealColors.White,
    fontFamily = NunitoSansFamily,
    fontSize = BorealFontSizes.Input,
    textAlign = TextAlign.Center,
    modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
  )
}
