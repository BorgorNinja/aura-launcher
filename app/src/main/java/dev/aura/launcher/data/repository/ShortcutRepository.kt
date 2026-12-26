package dev.aura.launcher.data.repository

import android.content.Context
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Process
import dev.aura.launcher.search.AppSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** An app shortcut, such as "Start a run" from a fitness app. */
data class LauncherShortcut(
    val packageName: String,
    val id:          String,
    val label:       String
)

/**
 * Queries app shortcuts through LauncherApps. The platform only returns shortcut details to
 * the default Home app, so when this app is not the default, the search finds none.
 */
class ShortcutRepository(private val context: Context) {

    private val launcherApps: LauncherApps? by lazy {
        context.getSystemService(LauncherApps::class.java)
    }

    /** Shortcuts whose label matches [query]. Empty when the platform withholds shortcut access. */
    suspend fun search(query: String, limit: Int = 4): List<LauncherShortcut> = withContext(Dispatchers.IO) {
        val apps = launcherApps ?: return@withContext emptyList()
        if (Build.VERSION.SDK_INT < 25) return@withContext emptyList()
        val q = AppSearch.normalize(query).filter { it.isLetterOrDigit() }
        if (q.length < 2) return@withContext emptyList()

        val shortcuts = try {
            if (!apps.hasShortcutHostPermission()) return@withContext emptyList()
            val request = LauncherApps.ShortcutQuery().setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
            )
            apps.getShortcuts(request, Process.myUserHandle()) ?: emptyList()
        } catch (e: SecurityException) {
            emptyList()
        } catch (e: IllegalStateException) {
            emptyList()
        }

        shortcuts.asSequence()
            .filter { it.isEnabled }
            .filter { shortcut ->
                val label = shortcut.shortLabel?.toString().orEmpty()
                AppSearch.normalize(label).filter { it.isLetterOrDigit() }.contains(q)
            }
            .take(limit)
            .map { shortcut ->
                LauncherShortcut(
                    packageName = shortcut.`package`,
                    id          = shortcut.id,
                    label       = shortcut.shortLabel?.toString().orEmpty()
                )
            }
            .toList()
    }

    /** Opens a shortcut. Returns false if the platform refuses. */
    fun start(shortcut: LauncherShortcut): Boolean = runCatching {
        launcherApps?.startShortcut(shortcut.packageName, shortcut.id, null, null, Process.myUserHandle())
    }.isSuccess
}
