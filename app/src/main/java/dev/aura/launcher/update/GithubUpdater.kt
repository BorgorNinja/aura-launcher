package dev.aura.launcher.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks the latest published GitHub Release and installs its APK through Android's
 * package installer. Android always shows its normal install confirmation.
 */
object GithubUpdater {
    data class Release(val version: String, val apkUrl: String, val releaseUrl: String)

    suspend fun checkForUpdate(currentVersion: String): Release? = withContext(Dispatchers.IO) {
        val connection = (URL("https://api.github.com/repos/BorgorNinja/aura-launcher/releases/latest")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 15000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "AuraLauncher-Updater")
        }
        try {
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("GitHub returned HTTP ${connection.responseCode}")
            }
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val tag = json.optString("tag_name").removePrefix("v")
            val releaseUrl = json.optString("html_url")
            val assets = json.optJSONArray("assets") ?: JSONObject.NULL
            if (assets !is org.json.JSONArray) {
                throw IllegalStateException("This release has no APK asset")
            }
            var apkUrl: String? = null
            for (index in 0 until assets.length()) {
                val asset = assets.getJSONObject(index)
                val name = asset.optString("name")
                if (name.contains("release", ignoreCase = true) && name.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url")
                    break
                }
            }
            val url = apkUrl ?: throw IllegalStateException("No signed release APK is attached. Configure the stable GitHub signing key first.")
            if (compareVersions(tag, currentVersion) <= 0) null
            else Release(tag, url, releaseUrl)
        } finally {
            connection.disconnect()
        }
    }

    suspend fun downloadApk(context: Context, apkUrl: String): Uri = withContext(Dispatchers.IO) {
        val manager = context.getSystemService(DownloadManager::class.java)
        val request = DownloadManager.Request(Uri.parse(apkUrl))
            .setTitle("Aura Launcher update")
            .setDescription("Downloading the latest Aura Launcher APK")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(
                context,
                Environment.DIRECTORY_DOWNLOADS,
                "aura-launcher-update.apk"
            )
        val downloadId = manager.enqueue(request)
        var completedUri: Uri? = null
        var attempts = 0
        while (completedUri == null && attempts < 600) {
            val query = DownloadManager.Query().setFilterById(downloadId)
            manager.query(query)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    when (cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                        DownloadManager.STATUS_SUCCESSFUL -> {
                            completedUri = Uri.parse(
                                cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))
                            )
                        }
                        DownloadManager.STATUS_FAILED -> {
                            val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                            throw IllegalStateException("APK download failed (code $reason)")
                        }
                    }
                }
            }
            if (completedUri == null) {
                attempts++
                delay(500)
            }
        }
        val downloaded = completedUri ?: throw IllegalStateException("Download timed out")
        val file = java.io.File(downloaded.path ?: throw IllegalStateException("Invalid downloaded file URI"))
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun installIntent(context: Context, apkUri: Uri): Intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun openInstallPermissionSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun compareVersions(left: String, right: String): Int {
        fun parts(value: String) = Regex("\\d+").findAll(value).mapNotNull { it.value.toIntOrNull() }.toList()
        val a = parts(left)
        val b = parts(right)
        for (index in 0 until maxOf(a.size, b.size)) {
            val comparison = (a.getOrElse(index) { 0 }).compareTo(b.getOrElse(index) { 0 })
            if (comparison != 0) return comparison
        }
        return 0
    }
}

@Composable
fun AppUpdaterCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("Check GitHub for the latest stable release.") }
    var release by remember { mutableStateOf<GithubUpdater.Release?>(null) }
    var busy by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("App Updates", style = MaterialTheme.typography.titleMedium)
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(
                enabled = !busy,
                onClick = {
                    scope.launch {
                        busy = true
                        status = "Checking for updates…"
                        try {
                            val latest = GithubUpdater.checkForUpdate(dev.aura.launcher.BuildConfig.VERSION_NAME)
                            release = latest
                            status = if (latest == null) "Aura Launcher is up to date."
                                else "Version ${latest.version} is available."
                        } catch (error: Exception) {
                            status = error.message ?: "Could not check for updates."
                        } finally {
                            busy = false
                        }
                    }
                }
            ) { Text(if (busy) "Please wait…" else "Check for updates") }

            release?.let { latest ->
                Button(
                    enabled = !busy,
                    onClick = {
                        scope.launch {
                            busy = true
                            try {
                                if (!context.packageManager.canRequestPackageInstalls()) {
                                    status = "Allow Aura Launcher to install updates, then tap Download & install again."
                                    GithubUpdater.openInstallPermissionSettings(context)
                                } else {
                                    status = "Downloading version ${latest.version}…"
                                    val uri = GithubUpdater.downloadApk(context, latest.apkUrl)
                                    context.startActivity(GithubUpdater.installIntent(context, uri))
                                    status = "Download complete. Confirm the Android installation prompt."
                                }
                            } catch (error: Exception) {
                                status = error.message ?: "Update could not be installed."
                            } finally {
                                busy = false
                            }
                        }
                    }
                ) { Text("Download & install") }
            }
        }
    }
}
