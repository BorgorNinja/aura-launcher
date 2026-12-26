package dev.aura.launcher.search

/** A system settings page reachable from search. [action] is an Intent action string. */
data class SettingsShortcut(
    val title:    String,
    val action:   String,
    val keywords: List<String>
)

/**
 * Offline shortcuts to common system settings pages. Each page is a public Settings
 * action, so no permission is needed. Matching uses the same normalisation as app search.
 */
object SettingsShortcuts {

    private val ALL = listOf(
        SettingsShortcut("Wi-Fi", "android.settings.WIFI_SETTINGS",
            listOf("wifi", "wi-fi", "wireless", "network", "internet")),
        SettingsShortcut("Bluetooth", "android.settings.BLUETOOTH_SETTINGS",
            listOf("bluetooth", "pair", "devices")),
        SettingsShortcut("Airplane mode", "android.settings.AIRPLANE_MODE_SETTINGS",
            listOf("airplane", "flight")),
        SettingsShortcut("Display", "android.settings.DISPLAY_SETTINGS",
            listOf("display", "brightness", "screen", "dark mode")),
        SettingsShortcut("Sound", "android.settings.SOUND_SETTINGS",
            listOf("sound", "volume", "ringtone", "vibrate", "silent")),
        SettingsShortcut("Battery", "android.settings.BATTERY_SAVER_SETTINGS",
            listOf("battery", "power", "battery saver")),
        SettingsShortcut("Location", "android.settings.LOCATION_SOURCE_SETTINGS",
            listOf("location", "gps")),
        SettingsShortcut("Notifications", "android.settings.ALL_APPS_NOTIFICATION_SETTINGS",
            listOf("notifications", "alerts")),
        SettingsShortcut("Security", "android.settings.SECURITY_SETTINGS",
            listOf("security", "lock", "password", "fingerprint")),
        SettingsShortcut("Accessibility", "android.settings.ACCESSIBILITY_SETTINGS",
            listOf("accessibility", "talkback")),
        SettingsShortcut("Date and time", "android.settings.DATE_SETTINGS",
            listOf("date", "time", "clock", "timezone")),
        SettingsShortcut("Apps", "android.settings.APPLICATION_SETTINGS",
            listOf("apps", "applications", "permissions")),
        SettingsShortcut("Home app", "android.settings.HOME_SETTINGS",
            listOf("launcher", "home", "default home")),
        SettingsShortcut("Storage", "android.settings.INTERNAL_STORAGE_SETTINGS",
            listOf("storage", "space", "memory"))
    )

    /** Pages whose title or keywords contain [query]. Short queries match nothing, to keep results quiet. */
    fun match(query: String): List<SettingsShortcut> {
        val q = AppSearch.normalize(query).filter { it.isLetterOrDigit() }
        if (q.length < 2) return emptyList()
        return ALL.filter { shortcut ->
            AppSearch.normalize(shortcut.title).contains(q) ||
                shortcut.keywords.any { AppSearch.normalize(it).contains(q) }
        }.take(4)
    }
}
