package au.cardprice.scanner.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import au.cardprice.scanner.BuildConfig
import au.cardprice.scanner.ui.C
import au.cardprice.scanner.ui.Sq
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * When the app opens, checks GitHub for a newer version. If there is one, shows what's new
 * and lets the user download and install it in place (their card list is kept).
 */
@Composable
fun UpdatePrompt() {
    val ctx = LocalContext.current
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<Updater.Update?>(null) }
    var later by rememberSaveable { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var file by remember { mutableStateOf<File?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var waitingForPermission by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        update = try {
            withContext(Dispatchers.IO) { Updater.check() }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null // no internet or GitHub busy: try again next time the app opens
        }
    }

    fun installNow(apk: File) {
        if (Updater.canInstall(ctx)) {
            message = null
            Updater.install(ctx, apk)
        } else {
            waitingForPermission = true
            message = "Turn on \"Allow from this source\" for Card Price, then come back."
            Updater.openInstallPermission(ctx)
        }
    }

    // Coming back from the permission screen: carry on installing.
    LifecycleResumeEffect(waitingForPermission) {
        val apk = file
        if (waitingForPermission && apk != null && Updater.canInstall(ctx)) {
            waitingForPermission = false
            installNow(apk)
        }
        onPauseOrDispose { }
    }

    val u = update ?: return
    if (later) return

    AlertDialog(
        onDismissRequest = { if (progress == null) later = true },
        containerColor = C.Surface,
        shape = Sq,
        title = { Text("Update available", color = C.Text, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Version ${u.versionName} is ready. You have ${BuildConfig.VERSION_NAME}.",
                    color = C.Text, fontSize = 15.sp,
                )
                if (u.whatsNew.isNotEmpty()) {
                    Text("What's new", color = C.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    u.whatsNew.forEach { Text("• $it", color = C.Text, fontSize = 14.sp) }
                }
                Text("Your card list is kept.", color = C.Muted, fontSize = 13.sp)
                progress?.let {
                    LinearProgressIndicator(
                        progress = { it / 100f }, color = C.Accent, trackColor = C.Border,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(if (it < 100) "Downloading $it%" else "Downloaded", color = C.Muted, fontSize = 13.sp)
                }
                message?.let { Text(it, color = C.Down, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            val apk = file
            when {
                apk != null -> TextButton(onClick = { installNow(apk) }) {
                    Text("INSTALL", color = C.Accent, fontWeight = FontWeight.Bold)
                }
                progress != null -> TextButton(onClick = {}, enabled = false) {
                    Text("DOWNLOADING…", color = C.Muted)
                }
                else -> TextButton(onClick = {
                    progress = 0
                    message = null
                    scope.launch {
                        try {
                            val f = withContext(Dispatchers.IO) {
                                Updater.download(ctx, u.apkUrl) { p -> scope.launch { progress = p } }
                            }
                            progress = 100
                            file = f
                            installNow(f)
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            progress = null
                            message = "Download failed. Check your internet, or use \"Open download page\"."
                        }
                    }
                }) { Text("UPDATE", color = C.Accent, fontWeight = FontWeight.Bold) }
            }
        },
        dismissButton = {
            if (message?.startsWith("Download failed") == true) {
                TextButton(onClick = { uri.openUri(Updater.DOWNLOAD_PAGE) }) {
                    Text("OPEN DOWNLOAD PAGE", color = C.Muted)
                }
            } else if (progress == null) {
                TextButton(onClick = { later = true }) { Text("LATER", color = C.Muted) }
            }
        },
    )
}
