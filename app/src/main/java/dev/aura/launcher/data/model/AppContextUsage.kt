package dev.aura.launcher.data.model

import androidx.room.Entity

/**
 * Small, local-only aggregate for contextual suggestions.
 * Buckets store counts/timestamps only; no app content or notification text.
 */
@Entity(
    tableName = "app_context_usage",
    primaryKeys = ["packageName", "bucket"]
)
data class AppContextUsage(
    val packageName: String,
    val bucket: String,
    val launchCount: Int,
    val lastLaunchMs: Long
)
