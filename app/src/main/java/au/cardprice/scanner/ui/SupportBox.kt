package au.cardprice.scanner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import au.cardprice.scanner.BuildConfig
import java.net.URLEncoder

/**
 * Small "support the developer" box. The PayPal email and bank details are filled in
 * at build time from private GitHub secrets; any that are blank are hidden.
 */
@Composable
fun SupportBox() {
    val paypal = BuildConfig.SUPPORT_PAYPAL
    val name = BuildConfig.SUPPORT_BANK_NAME
    val bsb = BuildConfig.SUPPORT_BSB
    val account = BuildConfig.SUPPORT_ACCOUNT
    val hasBank = bsb.isNotBlank() && account.isNotBlank()
    if (paypal.isBlank() && !hasBank) return

    val clipboard = LocalClipboardManager.current
    val uri = LocalUriHandler.current
    var copied by remember { mutableStateOf<String?>(null) }
    fun copy(label: String, value: String) {
        clipboard.setText(AnnotatedString(value))
        copied = label
    }

    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp).clip(Sq).background(C.Surface)
            .border(1.dp, C.Border, Sq).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.Favorite, contentDescription = null, tint = C.Accent, modifier = Modifier.size(18.dp))
            Text("SUPPORT THE APP", color = C.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
        Text("Feel free to support if this helps.", color = C.Muted, fontSize = 14.sp)

        if (paypal.isNotBlank()) {
            DetailRow("PayPal", paypal) { copy("PayPal email", paypal) }
            OutlinedButton(
                onClick = {
                    val enc = URLEncoder.encode(paypal, "UTF-8")
                    uri.openUri(
                        "https://www.paypal.com/cgi-bin/webscr?cmd=_donations&business=$enc" +
                            "&item_name=Card+Price+app&currency_code=AUD"
                    )
                },
                shape = Sq,
                border = androidx.compose.foundation.BorderStroke(1.dp, C.Accent),
                modifier = Modifier.fillMaxWidth().height(44.dp),
            ) { Text("Open PayPal", color = C.Accent, fontWeight = FontWeight.Bold) }
        }

        if (hasBank) {
            HorizontalDivider(color = C.Border)
            Text("Bank transfer (Australia)", color = C.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            if (name.isNotBlank()) DetailRow("Name", name) { copy("Name", name) }
            DetailRow("BSB", bsb) { copy("BSB", bsb) }
            DetailRow("Account", account) { copy("Account number", account) }
        }

        copied?.let { Text("$it copied", color = C.Accent, fontSize = 12.sp) }
    }
}

@Composable
private fun DetailRow(label: String, value: String, onCopy: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = C.Muted, fontSize = 13.sp, modifier = Modifier.width(64.dp))
        Text(
            value, color = C.Text, fontSize = 14.sp, fontFamily = Mono, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onCopy) {
            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy $label", tint = C.Muted, modifier = Modifier.size(18.dp))
        }
    }
}
