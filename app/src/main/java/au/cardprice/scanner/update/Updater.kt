package au.cardprice.scanner.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import au.cardprice.scanner.BuildConfig
import au.cardprice.scanner.data.Http
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks GitHub for a newer build of the app. Each build publishes the "latest" release,
 * whose notes start with "versionCode: N" followed by "What's new:" lines.
 */
object Updater {
    private const val RELEASE_API = "https://api.github.com/repos/KhoaTran11/tcgscanner/releases/tags/latest"
    const val DOWNLOAD_PAGE = "https://github.com/KhoaTran11/tcgscanner/releases/latest"
    private const val APK_URL = "https://github.com/KhoaTran11/tcgscanner/releases/download/latest/CardPriceScanner.apk"

    data class Update(val versionName: String, val versionCode: Int, val whatsNew: List<String>, val apkUrl: String)

    /** Returns the update if GitHub has a newer version than this app. Call from Dispatchers.IO. */
    fun check(): Update? {
        val o = JSONObject(Http.get(RELEASE_API, mapOf("Accept" to "application/vnd.github+json")))
        val body = o.optString("body")
        val code = Regex("""versionCode:\s*(\d+)""").find(body)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        if (code <= BuildConfig.VERSION_CODE) return null
        val name = Regex("""v(\d+(\.\d+)*)""").find(o.optString("name"))?.groupValues?.get(1) ?: "$code"
        val notes = body.substringAfter("What's new:", "")
            .substringBefore("On your phone:")
            .lines().map { it.trim().removePrefix("-").trim() }
            .filter { it.isNotBlank() }
            .take(8)
        val assets = o.optJSONArray("assets")
        var apk = APK_URL
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                if (a.optString("name").endsWith(".apk")) apk = a.optString("browser_download_url", apk)
            }
        }
        return Update(name, code, notes, apk)
    }

    /** Downloads the APK into the app's cache. [onProgress] gets 0..100. Call from Dispatchers.IO. */
    fun download(context: Context, url: String, onProgress: (Int) -> Unit): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "CardPriceScanner-update.apk")
        var link = url
        var conn: HttpURLConnection
        var hops = 0
        while (true) { // follow GitHub's redirect to its download server
            conn = URL(link).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("User-Agent", "CardPriceScanner")
            val code = conn.responseCode
            if (code in 300..399 && hops < 5) {
                link = conn.getHeaderField("Location") ?: break
                conn.disconnect()
                hops++
                continue
            }
            if (code !in 200..299) throw IllegalStateException("Download failed (HTTP $code)")
            break
        }
        val total = conn.contentLengthLong
        conn.inputStream.use { input ->
            out.outputStream().use { output ->
                val buf = ByteArray(64 * 1024)
                var done = 0L
                var last = -1
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                    done += n
                    if (total > 0) {
                        val pct = (done * 100 / total).toInt()
                        if (pct != last) { last = pct; onProgress(pct) }
                    }
                }
            }
        }
        conn.disconnect()
        return out
    }

    /** True if Android lets this app open the installer (the "Install unknown apps" switch). */
    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Opens the settings page where the user allows this app to install updates. */
    fun openInstallPermission(context: Context) {
        val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
    }

    /** Opens Android's installer for the downloaded APK. */
    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        val i = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
    }
}
