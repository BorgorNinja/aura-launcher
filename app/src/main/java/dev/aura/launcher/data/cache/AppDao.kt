package dev.aura.launcher.data.cache

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import dev.aura.launcher.data.model.AppInfo
import dev.aura.launcher.data.model.AppContextUsage
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {

    @Query("SELECT * FROM app_index ORDER BY label ASC")
    fun observeAll(): Flow<List<AppInfo>>

    @Query("SELECT * FROM app_index WHERE category = :cat ORDER BY launchCount DESC")
    fun byCategory(cat: Int): Flow<List<AppInfo>>

    /**
     * Upsert that preserves launchCount / lastLaunchMs for apps that already
     * exist. Callers (AppIndexCache.buildAppInfo) always construct AppInfo
     * with those fields at their defaults (0), since a scan has no way to
     * know existing stats. A plain @Insert(REPLACE) here would silently zero
     * out frecency data on every full scan (every onResume, 30s-debounced)
     * and on every ACTION_PACKAGE_REPLACED/CHANGED broadcast — which is
     * exactly what was happening before this fix. Insert-if-new, otherwise
     * update only label/category on the existing row.
     */
    @Transaction
    suspend fun upsertAll(apps: List<AppInfo>) {
        for (app in apps) {
            val inserted = insertIgnore(app)
            if (inserted == -1L) {
                updateLabelAndCategory(app.packageName, app.label, app.category)
            }
        }
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(app: AppInfo): Long

    @Query("UPDATE app_index SET label = :label, category = :category WHERE packageName = :packageName")
    suspend fun updateLabelAndCategory(packageName: String, label: String, category: Int)

    /** Remove all rows whose package is not in the active list. */
    @Query("DELETE FROM app_index WHERE packageName NOT IN (:active)")
    suspend fun pruneUninstalled(active: List<String>)

    /** Delete a single package — used when an app is uninstalled. */
    @Query("DELETE FROM app_index WHERE packageName = :pkg")
    suspend fun delete(pkg: String)

    @Query("""
        UPDATE app_index
        SET launchCount = launchCount + 1, lastLaunchMs = :nowMs
        WHERE packageName = :pkg
    """)
    suspend fun recordLaunch(pkg: String, nowMs: Long = System.currentTimeMillis())

    @Query("""
        SELECT app_index.* FROM app_index
        INNER JOIN app_context_usage
            ON app_index.packageName = app_context_usage.packageName
        WHERE app_context_usage.bucket = :bucket
        ORDER BY app_context_usage.launchCount DESC, app_context_usage.lastLaunchMs DESC
        LIMIT :limit
    """)
    fun contextualApps(bucket: String, limit: Int = 5): Flow<List<AppInfo>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertContextUsage(row: AppContextUsage)

    @Query("""
        UPDATE app_context_usage
        SET launchCount = launchCount + 1, lastLaunchMs = :nowMs
        WHERE packageName = :pkg AND bucket = :bucket
    """)
    suspend fun incrementContextUsage(pkg: String, bucket: String, nowMs: Long)

    @Transaction
    suspend fun recordContextLaunch(pkg: String, bucket: String, nowMs: Long = System.currentTimeMillis()) {
        insertContextUsage(AppContextUsage(pkg, bucket, 0, 0L))
        incrementContextUsage(pkg, bucket, nowMs)
    }

    /** Zero all frecency and context-history stats from the Settings reset action. */
    @Query("UPDATE app_index SET launchCount = 0, lastLaunchMs = 0")
    suspend fun resetFrecency()

    @Query("DELETE FROM app_context_usage")
    suspend fun clearContextHistory()
}
