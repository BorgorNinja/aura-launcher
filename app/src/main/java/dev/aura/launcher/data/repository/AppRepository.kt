package dev.aura.launcher.data.repository

import android.app.WallpaperManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import java.util.Calendar
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import dev.aura.launcher.data.cache.AppDatabase
import dev.aura.launcher.data.model.AppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class AppRepository(context: Context) {

    private val appContext = context.applicationContext
    private val dao = AppDatabase.get(appContext).appDao()
    private val pm  = appContext.packageManager

    val allApps: Flow<List<AppInfo>> = dao.observeAll()
    private val contextBucket = MutableStateFlow(currentContextBucket(appContext))
    val contextualApps: Flow<List<AppInfo>> =
        contextBucket.flatMapLatest { bucket -> dao.contextualApps(bucket, limit = 5) }

    fun byCategory(cat: Int): Flow<List<AppInfo>> = dao.byCategory(cat)

    /** Clear both global frecency and contextual launch history. */
    suspend fun resetFrecencyStats() {
        dao.resetFrecency()
        dao.clearContextHistory()
    }

    suspend fun iconFor(packageName: String): Drawable? =
        withContext(Dispatchers.IO) {
            runCatching { pm.getApplicationIcon(packageName) }.getOrNull()
        }

    suspend fun launch(context: Context, packageName: String) {
        val intent = pm.getLaunchIntentForPackage(packageName)
            ?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) } ?: return
        context.startActivity(intent)
        val bucket = currentContextBucket(context)
        contextBucket.value = bucket
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            dao.recordLaunch(packageName, now)
            dao.recordContextLaunch(packageName, bucket, now)
        }
    }

    /**
     * Time-of-day buckets are the default. A connected headset/audio device
     * takes precedence as an explicit listening context. This uses public
     * AudioManager routing information and does not request Bluetooth access.
     */
    private fun currentContextBucket(context: Context): String {
        val audioManager = context.getSystemService(AudioManager::class.java)
        val audioOutputConnected = audioManager
            ?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            ?.any { device ->
                device.type in setOf(
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                    AudioDeviceInfo.TYPE_USB_HEADSET
                ) || (
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        device.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                )
            } == true
        if (audioOutputConnected) return "AUDIO"

        return when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..10 -> "MORNING"
            in 11..16 -> "AFTERNOON"
            in 17..21 -> "EVENING"
            else -> "NIGHT"
        }
    }

    suspend fun uninstall(context: Context, packageName: String) {
        // ACTION_UNINSTALL_PACKAGE is the canonical intent for app removal.
        // ACTION_DELETE is a generic content-deletion action that some OEM ROMs
        // (including XOS/Infinix) and Android 10+ strict-permission enforcement
        // may silently swallow when REQUEST_DELETE_PACKAGES is absent.
        // Using EXTRA_RETURN_RESULT = false keeps the old fire-and-forget
        // behaviour (no ActivityResult callback needed).
        val intent = Intent(Intent.ACTION_UNINSTALL_PACKAGE).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(Intent.EXTRA_RETURN_RESULT, false)
        }
        context.startActivity(intent)
    }

    suspend fun openAppInfo(context: Context, packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    suspend fun pickWallpaper(context: Context) {
        val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val target = if (pm.resolveActivity(intent, 0) != null) intent
                     else Intent(Intent.ACTION_SET_WALLPAPER).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(target)
    }
}
