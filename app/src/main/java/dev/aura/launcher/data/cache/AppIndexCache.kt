package dev.aura.launcher.data.cache

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import dev.aura.launcher.data.model.AppInfo
import dev.aura.launcher.util.IconCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong

/**
 * Maintains the Room app index. Full scans are a safety net; package broadcasts
 * perform incremental updates. A shared mutex prevents a stale full-scan
 * snapshot from pruning a package installed while that scan was running.
 */
object AppIndexCache {

    private const val TAG = "AuraAppIndex"
    private const val FULL_SCAN_DEBOUNCE_MS = 30_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val indexMutex = Mutex()
    private val lastFullScanMs = AtomicLong(0L)

    fun warmAsync(context: Context) {
        val appContext = context.applicationContext
        scope.launch { fullScan(appContext) }
    }

    private suspend fun fullScan(context: Context) = indexMutex.withLock {
        val now = System.currentTimeMillis()
        if (now - lastFullScanMs.get() < FULL_SCAN_DEBOUNCE_MS) return@withLock

        try {
            val pm = context.packageManager
            val dao = AppDatabase.get(context).appDao()
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            // MATCH_DISABLED_COMPONENTS so an OEM package manager (HyperOS)
            // that presents our component as disabled cannot hide apps from
            // the scan; the deprecated flags=0 overload is avoided on API 33+.
            val resolved = if (Build.VERSION.SDK_INT >= 33) {
                pm.queryIntentActivities(
                    intent,
                    PackageManager.ResolveInfoFlags.of(
                        PackageManager.MATCH_DISABLED_COMPONENTS.toLong()
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, PackageManager.MATCH_DISABLED_COMPONENTS)
            }
            val scanned = resolved.mapNotNull { ri ->
                runCatching {
                    val label = ri.loadLabel(pm).toString()
                    buildAppInfo(pm, ri.activityInfo.applicationInfo, label)
                }.onFailure {
                    Log.w(TAG, "Skipping ${ri.activityInfo.packageName}/${ri.activityInfo.name}", it)
                }.getOrNull()
            }.distinctBy { it.packageName }
            // Aura must always list itself: if the OEM scan omits our own
            // component, synthesize the entry instead of letting prune delete it.
            val apps = if (scanned.any { it.packageName == context.packageName }) {
                scanned
            } else {
                val self = runCatching {
                    val ai = pm.getApplicationInfo(context.packageName, 0)
                    buildAppInfo(pm, ai, pm.getApplicationLabel(ai).toString())
                }.onFailure { Log.w(TAG, "Self-insert failed", it) }.getOrNull()
                if (self == null) scanned else scanned + self
            }

            dao.upsertAll(apps)
            if (apps.isNotEmpty()) {
                dao.pruneUninstalled(apps.map { it.packageName })
            }
            // Only throttle after a successful scan; failures can retry next time.
            lastFullScanMs.set(System.currentTimeMillis())
        } catch (error: Exception) {
            Log.w(TAG, "Full app index scan failed; it will be retried later", error)
        }
    }

    fun indexPackage(context: Context, packageName: String) {
        val appContext = context.applicationContext
        scope.launch {
            indexMutex.withLock {
                try {
                    val pm = appContext.packageManager
                    // No launch-intent gate: some OEMs return null here for
                    // their own/launcher packages; buildAppInfo falls back to
                    // the application label when label is null.
                    val intent = pm.getLaunchIntentForPackage(packageName)
                    val resolved = intent?.let { pm.resolveActivity(it, 0) }
                    val label = resolved?.loadLabel(pm)?.toString()
                    val appInfo = pm.getApplicationInfo(packageName, 0)
                    val app = buildAppInfo(pm, appInfo, label)
                    AppDatabase.get(appContext).appDao().upsertAll(listOf(app))
                    IconCache.evict(packageName)
                } catch (error: PackageManager.NameNotFoundException) {
                    // The package may have been removed before the broadcast was handled.
                    AppDatabase.get(appContext).appDao().delete(packageName)
                    IconCache.evict(packageName)
                } catch (error: Exception) {
                    Log.w(TAG, "Could not index package $packageName", error)
                }
            }
        }
    }

    fun removePackage(context: Context, packageName: String) {
        val appContext = context.applicationContext
        scope.launch {
            indexMutex.withLock {
                runCatching {
                    AppDatabase.get(appContext).appDao().delete(packageName)
                    IconCache.evict(packageName)
                }.onFailure { Log.w(TAG, "Could not remove package $packageName", it) }
            }
        }
    }

    private fun buildAppInfo(
        pm: PackageManager,
        ai: ApplicationInfo,
        explicitLabel: String? = null
    ): AppInfo {
        val category = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ai.category
        } else {
            ApplicationInfo.CATEGORY_UNDEFINED
        }
        return AppInfo(
            packageName = ai.packageName,
            label = explicitLabel ?: pm.getApplicationLabel(ai).toString(),
            category = category
        )
    }
}
