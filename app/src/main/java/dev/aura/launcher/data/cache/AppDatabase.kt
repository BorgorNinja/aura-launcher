package dev.aura.launcher.data.cache

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import dev.aura.launcher.data.model.AppInfo

@Database(
    entities     = [AppInfo::class],
    version      = 1,
    exportSchema = true   // Schema JSON is written to app/schemas/ and committed to git.
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun appDao(): AppDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "aura_index.db"
                )
                    // No fallbackToDestructiveMigration(): it would silently wipe launchCount
                    // and lastLaunchMs, which are the frecency data. Any future schema change
                    // needs an explicit Migration(from, to) added here.
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
