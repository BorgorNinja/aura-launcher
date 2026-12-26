package dev.aura.launcher.data.cache

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.aura.launcher.data.model.AppInfo
import dev.aura.launcher.data.model.AppContextUsage

@Database(
    entities     = [AppInfo::class, AppContextUsage::class],
    version      = 2,
    exportSchema = true   // Schema JSON is written to app/schemas/ and committed to git.
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun appDao(): AppDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `app_context_usage` (
                        `packageName` TEXT NOT NULL,
                        `bucket` TEXT NOT NULL,
                        `launchCount` INTEGER NOT NULL,
                        `lastLaunchMs` INTEGER NOT NULL,
                        PRIMARY KEY(`packageName`, `bucket`)
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "aura_index.db"
                )
                    // Preserve existing app/frecency rows while introducing context history.
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
