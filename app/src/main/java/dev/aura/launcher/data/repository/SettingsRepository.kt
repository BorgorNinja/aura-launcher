package dev.aura.launcher.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.aura.launcher.data.model.AuraSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import dev.aura.launcher.data.model.HomeCell
import dev.aura.launcher.data.model.HomeGridCodec

private val Context.dataStore by preferencesDataStore("aura_settings")

class SettingsRepository(private val context: Context) {

    companion object {
        val KEY_GRID_COLUMNS      = intPreferencesKey("grid_columns")
        val KEY_DARK_THEME_MODE   = stringPreferencesKey("dark_theme_mode")
        val KEY_NOTIFICATION_DOTS = booleanPreferencesKey("notification_dots")
        val KEY_SHOW_GLANCE       = booleanPreferencesKey("show_glance")
        val KEY_WALLPAPER_SCRIM   = booleanPreferencesKey("wallpaper_scrim")
        val KEY_SEARCH_SHORTCUTS  = booleanPreferencesKey("search_shortcuts")
        val KEY_WIDGET_IDS        = stringPreferencesKey("widget_ids")
        val KEY_WIDGET_HEIGHTS    = stringPreferencesKey("widget_heights")
        val KEY_SWIPE_DOWN_ACTION = stringPreferencesKey("swipe_down_action")
        val KEY_DOUBLE_TAP_ACTION = stringPreferencesKey("double_tap_action")
        val KEY_COLOR_THEME       = stringPreferencesKey("color_theme")
        val KEY_DOCK_GROUP        = intPreferencesKey("dock_group")
        // 15 slots: 3 groups × 5 slots, pipe-separated; empty string = vacant
        val KEY_DOCK_SLOTS        = stringPreferencesKey("dock_slots")
        val KEY_HOME_GRID         = stringPreferencesKey("home_grid")
        // ── Home (handoff §6B.1) ──
        val KEY_SHOW_HOME_LABELS  = booleanPreferencesKey("show_home_labels")
        val KEY_SHELF_ENABLED     = booleanPreferencesKey("shelf_enabled")
        val KEY_LOCK_LAYOUT       = booleanPreferencesKey("lock_layout")
        val KEY_HOME_ICON_SIZE    = floatPreferencesKey("home_icon_size")
        // ── At-a-Glance (handoff §6B.2) ──
        val KEY_NEXT_ALARM        = booleanPreferencesKey("next_alarm")
        val KEY_BATTERY_ETA       = booleanPreferencesKey("battery_eta")
        val KEY_AUDIO_MEDIA       = booleanPreferencesKey("audio_media")
        val KEY_UNREAD_SUMMARY    = booleanPreferencesKey("unread_summary")
        val KEY_USE_24H_CLOCK     = booleanPreferencesKey("use_24h_clock")
        // ── Dock (handoff §6B.3) ──
        val KEY_TRI_DOCK_ENABLED  = booleanPreferencesKey("tri_dock_enabled")
        val KEY_DOCK_COLUMNS      = intPreferencesKey("dock_columns")
        val KEY_DOCK_GLASS_CAPSULE = booleanPreferencesKey("dock_glass_capsule")
        val KEY_SHOW_DOCK_LABELS  = booleanPreferencesKey("show_dock_labels")
        val KEY_SMART_VACANT_FILL = booleanPreferencesKey("smart_vacant_fill")
        // ── App Drawer & Search (handoff §6B.4) ──
        val KEY_DRAWER_COLUMNS    = intPreferencesKey("drawer_columns")
        val KEY_SUGGESTED_ROW     = booleanPreferencesKey("suggested_row")
        val KEY_DEDUPLICATE_DOCK  = booleanPreferencesKey("deduplicate_dock")
        val KEY_CATEGORY_CHIPS    = booleanPreferencesKey("category_chips")
        val KEY_SEARCH_BAR_POSITION = stringPreferencesKey("search_bar_position")
        val KEY_AUTO_OPEN_KEYBOARD = booleanPreferencesKey("auto_open_keyboard_on_swipe_up")
        val KEY_MATH_AND_SETTINGS_SEARCH = booleanPreferencesKey("math_and_settings_search")
    }

    val settings: Flow<AuraSettings> = context.dataStore.data.map { prefs ->
        AuraSettings(
            gridColumns      = prefs[KEY_GRID_COLUMNS]      ?: 4,
            darkThemeMode    = prefs[KEY_DARK_THEME_MODE]   ?: "system",
            notificationDots = prefs[KEY_NOTIFICATION_DOTS] ?: false,
            showGlance = prefs[KEY_SHOW_GLANCE] ?: true,
            wallpaperScrim = prefs[KEY_WALLPAPER_SCRIM] ?: true,
            searchShortcuts = prefs[KEY_SEARCH_SHORTCUTS] ?: true,
            swipeDownAction  = prefs[KEY_SWIPE_DOWN_ACTION] ?: "notifications",
            doubleTapAction  = prefs[KEY_DOUBLE_TAP_ACTION] ?: "none",
            colorTheme       = prefs[KEY_COLOR_THEME]       ?: "dynamic",
            activeDockGroup  = prefs[KEY_DOCK_GROUP]        ?: 0,
            // ── Home (handoff §6B.1); defaults match AuraSettings so existing installs are unaffected ──
            showHomeLabels   = prefs[KEY_SHOW_HOME_LABELS]  ?: true,
            shelfEnabled     = prefs[KEY_SHELF_ENABLED]     ?: true,
            lockLayout       = prefs[KEY_LOCK_LAYOUT]       ?: false,
            homeIconSize     = prefs[KEY_HOME_ICON_SIZE]    ?: 1.0f,
            // ── At-a-Glance (handoff §6B.2) ──
            nextAlarm        = prefs[KEY_NEXT_ALARM]        ?: true,
            batteryEta       = prefs[KEY_BATTERY_ETA]       ?: true,
            audioMedia       = prefs[KEY_AUDIO_MEDIA]       ?: true,
            unreadSummary    = prefs[KEY_UNREAD_SUMMARY] ?: true,
            use24HourClock   = prefs[KEY_USE_24H_CLOCK]     ?: false,
            // ── Dock (handoff §6B.3) ──
            triDockEnabled   = prefs[KEY_TRI_DOCK_ENABLED]  ?: true,
            dockColumns      = prefs[KEY_DOCK_COLUMNS]      ?: 4,
            dockGlassCapsule = prefs[KEY_DOCK_GLASS_CAPSULE] ?: true,
            showDockLabels   = prefs[KEY_SHOW_DOCK_LABELS]  ?: false,
            smartVacantFill  = prefs[KEY_SMART_VACANT_FILL] ?: true,
            // ── App Drawer & Search (handoff §6B.4) ──
            // drawerColumns defaults to the Home gridColumns value until set explicitly.
            drawerColumns    = prefs[KEY_DRAWER_COLUMNS]    ?: prefs[KEY_GRID_COLUMNS] ?: 4,
            suggestedRow     = prefs[KEY_SUGGESTED_ROW]      ?: true,
            deduplicateDock  = prefs[KEY_DEDUPLICATE_DOCK]  ?: true,
            categoryChips    = prefs[KEY_CATEGORY_CHIPS]    ?: false,
            searchBarPosition = prefs[KEY_SEARCH_BAR_POSITION] ?: "bottom",
            autoOpenKeyboardOnSwipeUp = prefs[KEY_AUTO_OPEN_KEYBOARD] ?: false,
            mathAndSettingsSearch = prefs[KEY_MATH_AND_SETTINGS_SEARCH] ?: true
        )
    }

    val widgetIds: Flow<List<Int>> = context.dataStore.data.map { prefs ->
        (prefs[KEY_WIDGET_IDS] ?: "")
            .split(",").filter { it.isNotBlank() }.mapNotNull { it.toIntOrNull() }.distinct()
    }

    val widgetHeights: Flow<Map<Int, Int>> = context.dataStore.data.map { prefs ->
        (prefs[KEY_WIDGET_HEIGHTS] ?: "").split(";").mapNotNull { entry ->
            val parts = entry.split(":")
            val id = parts.getOrNull(0)?.toIntOrNull()
            val height = parts.getOrNull(1)?.toIntOrNull()
            if (id != null && height != null) id to height.coerceIn(80, 1200) else null
        }.toMap()
    }

    
    /** Emits a canonical 15-slot, three-group dock after legacy-layout migration. */
    val dockSlots: Flow<List<String?>> = context.dataStore.data.map { prefs ->
        decodeDockSlots(prefs[KEY_DOCK_SLOTS].orEmpty())
    }

    
    suspend fun setGridColumns(value: Int)          = context.dataStore.edit { it[KEY_GRID_COLUMNS]      = value.coerceIn(3, 6) }
    suspend fun setDarkThemeMode(value: String)     = context.dataStore.edit { it[KEY_DARK_THEME_MODE]   = value }
    suspend fun setNotificationDots(value: Boolean) = context.dataStore.edit { it[KEY_NOTIFICATION_DOTS] = value }
    suspend fun setShowGlance(value: Boolean)      = context.dataStore.edit { it[KEY_SHOW_GLANCE] = value }
    suspend fun setWallpaperScrim(value: Boolean)  = context.dataStore.edit { it[KEY_WALLPAPER_SCRIM] = value }
    suspend fun setSearchShortcuts(value: Boolean) = context.dataStore.edit { it[KEY_SEARCH_SHORTCUTS] = value }
    suspend fun setSwipeDownAction(action: String)  = context.dataStore.edit { it[KEY_SWIPE_DOWN_ACTION] = action }
    suspend fun setDoubleTapAction(action: String)  = context.dataStore.edit { it[KEY_DOUBLE_TAP_ACTION] = action }
    suspend fun setColorTheme(theme: String)        = context.dataStore.edit { it[KEY_COLOR_THEME]       = theme }
    // ── Home (handoff §6B.1) ──
    suspend fun setShowHomeLabels(value: Boolean)   = context.dataStore.edit { it[KEY_SHOW_HOME_LABELS] = value }
    suspend fun setShelfEnabled(value: Boolean)     = context.dataStore.edit { it[KEY_SHELF_ENABLED]    = value }
    suspend fun setLockLayout(value: Boolean)       = context.dataStore.edit { it[KEY_LOCK_LAYOUT]      = value }
    suspend fun setHomeIconSize(value: Float)       = context.dataStore.edit { it[KEY_HOME_ICON_SIZE]   = value.coerceIn(0.8f, 1.3f) }
    // ── At-a-Glance (handoff §6B.2) ──
    suspend fun setNextAlarm(value: Boolean)        = context.dataStore.edit { it[KEY_NEXT_ALARM]       = value }
    suspend fun setBatteryEta(value: Boolean)       = context.dataStore.edit { it[KEY_BATTERY_ETA]      = value }
    suspend fun setAudioMedia(value: Boolean)       = context.dataStore.edit { it[KEY_AUDIO_MEDIA]      = value }
    suspend fun setUse24HourClock(value: Boolean)   = context.dataStore.edit { it[KEY_USE_24H_CLOCK]    = value }
    suspend fun setUnreadSummary(value: Boolean) = context.dataStore.edit { it[KEY_UNREAD_SUMMARY] = value }
    // ── Dock (handoff §6B.3) ──
    suspend fun setTriDockEnabled(value: Boolean) = context.dataStore.edit { prefs ->
        prefs[KEY_TRI_DOCK_ENABLED] = value
        if (!value) prefs[KEY_DOCK_GROUP] = 0
    }
    suspend fun setDockColumns(value: Int)          = context.dataStore.edit { it[KEY_DOCK_COLUMNS]     = value.coerceIn(4, 5) }
    suspend fun setDockGlassCapsule(value: Boolean) = context.dataStore.edit { it[KEY_DOCK_GLASS_CAPSULE] = value }
    suspend fun setShowDockLabels(value: Boolean)   = context.dataStore.edit { it[KEY_SHOW_DOCK_LABELS] = value }
    suspend fun setSmartVacantFill(value: Boolean)  = context.dataStore.edit { it[KEY_SMART_VACANT_FILL] = value }
    // ── App Drawer & Search (handoff §6B.4) ──
    suspend fun setDrawerColumns(value: Int)        = context.dataStore.edit { it[KEY_DRAWER_COLUMNS]   = value.coerceIn(3, 6) }
    suspend fun setSuggestedRow(value: Boolean)     = context.dataStore.edit { it[KEY_SUGGESTED_ROW]    = value }
    suspend fun setDeduplicateDock(value: Boolean)  = context.dataStore.edit { it[KEY_DEDUPLICATE_DOCK] = value }
    suspend fun setCategoryChips(value: Boolean)    = context.dataStore.edit { it[KEY_CATEGORY_CHIPS]   = value }
    suspend fun setSearchBarPosition(value: String) = context.dataStore.edit { it[KEY_SEARCH_BAR_POSITION] = value }
    suspend fun setAutoOpenKeyboardOnSwipeUp(value: Boolean) = context.dataStore.edit { it[KEY_AUTO_OPEN_KEYBOARD] = value }
    suspend fun setMathAndSettingsSearch(value: Boolean) = context.dataStore.edit { it[KEY_MATH_AND_SETTINGS_SEARCH] = value }
    val homeCells: Flow<List<HomeCell?>> = context.dataStore.data.map { prefs ->
        HomeGridCodec.decode(prefs[KEY_HOME_GRID] ?: "")
    }

    suspend fun setHomeCells(cells: List<HomeCell?>) = context.dataStore.edit {
        it[KEY_HOME_GRID] = HomeGridCodec.encode(cells)
    }

    suspend fun setDockGroup(group: Int) = context.dataStore.edit { it[KEY_DOCK_GROUP] = group.coerceIn(0, 2) }

    suspend fun setDockSlot(absIndex: Int, packageName: String?) {
        context.dataStore.edit { prefs ->
            val slots = decodeDockSlots(prefs[KEY_DOCK_SLOTS].orEmpty()).map { it ?: "" }.toMutableList()
            slots[absIndex.coerceIn(0, 14)] = packageName ?: ""
            prefs[KEY_DOCK_SLOTS] = slots.joinToString("|")
        }
    }

    suspend fun setWidgetOrder(ids: List<Int>) = context.dataStore.edit { prefs ->
        prefs[KEY_WIDGET_IDS] = ids.filter { it > 0 }.distinct().joinToString(",")
    }

    suspend fun setWidgetHeight(id: Int, heightDp: Int) = context.dataStore.edit { prefs ->
        val values = (prefs[KEY_WIDGET_HEIGHTS] ?: "").split(";").mapNotNull { entry ->
            val parts = entry.split(":")
            val key = parts.getOrNull(0)?.toIntOrNull()
            val value = parts.getOrNull(1)?.toIntOrNull()
            if (key == null || value == null || key == id) null else key to value
        }.toMap().toMutableMap()
        values[id] = heightDp.coerceIn(80, 1200)
        prefs[KEY_WIDGET_HEIGHTS] = values.entries.joinToString(";") { "${it.key}:${it.value}" }
    }

    
    suspend fun addWidgetId(id: Int) = context.dataStore.edit { prefs ->
        val ids = (prefs[KEY_WIDGET_IDS] ?: "").split(",").filter { it.isNotBlank() }.toMutableList()
        if (!ids.contains(id.toString())) ids.add(id.toString())
        prefs[KEY_WIDGET_IDS] = ids.joinToString(",")
    }

    suspend fun removeWidgetId(id: Int) = context.dataStore.edit { prefs ->
        val ids = (prefs[KEY_WIDGET_IDS] ?: "")
            .split(",").filter { it.isNotBlank() && it != id.toString() }
        prefs[KEY_WIDGET_IDS] = ids.joinToString(",")
        val heights = (prefs[KEY_WIDGET_HEIGHTS] ?: "").split(";")
            .filter { it.substringBefore(":").toIntOrNull() != id }
        prefs[KEY_WIDGET_HEIGHTS] = heights.joinToString(";")
    }

    
    /**
     * Applies an old->new widget ID mapping after AppWidgetManager restores
     * widget IDs from a backup (they are never the same IDs as on the
     * original device). Called from AuraWidgetReceiver on
     * ACTION_APPWIDGET_HOST_RESTORED.
     */
    suspend fun remapWidgetIds(oldToNew: Map<Int, Int>) = context.dataStore.edit { prefs ->
        val ids = (prefs[KEY_WIDGET_IDS] ?: "")
            .split(",").filter { it.isNotBlank() }.mapNotNull { it.toIntOrNull() }
        prefs[KEY_WIDGET_IDS] = ids.joinToString(",") { (oldToNew[it] ?: it).toString() }
        val heights = (prefs[KEY_WIDGET_HEIGHTS] ?: "").split(";").mapNotNull { entry ->
            val parts = entry.split(":")
            val oldId = parts.getOrNull(0)?.toIntOrNull()
            val height = parts.getOrNull(1)?.toIntOrNull()
            if (oldId == null || height == null) null else (oldToNew[oldId] ?: oldId) to height
        }
        prefs[KEY_WIDGET_HEIGHTS] = heights.joinToString(";") { "${it.first}:${it.second}" }
    }
    private fun decodeDockSlots(raw: String): List<String?> {
        if (raw.isBlank()) return List(15) { null }
        val parts = raw.split("|").map { it.ifEmpty { null } }
        return when {
            parts.size >= 15 -> parts.take(15)
            parts.size >= 12 -> buildList {
                repeat(3) { group ->
                    addAll(parts.drop(group * 4).take(4))
                    add(null)
                }
            }
            parts.isNotEmpty() -> parts.take(4) + listOf(null) + List(10) { null }
            else -> List(15) { null }
        }
    }

}
