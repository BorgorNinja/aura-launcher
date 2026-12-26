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
            listOf("storage", "space", "memory")),
        SettingsShortcut("Mobile network", "android.settings.NETWORK_OPERATOR_SETTINGS",
            listOf("mobile network", "sim", "carrier", "cellular", "mobile data")),
        SettingsShortcut("Hotspot", "android.settings.TETHER_SETTINGS",
            listOf("hotspot", "tethering", "share internet")),
        SettingsShortcut("About phone", "android.settings.DEVICE_INFO_SETTINGS",
            listOf("about", "device info", "phone info", "model"))
    )

    /**
     * Pages whose title or keywords contain [query], title matches first.
     * Both sides are compacted (alphanumerics only) so multi-word queries like
     * "battery saver" match. Short queries match nothing, to keep results quiet.
     */
    fun match(query: String): List<SettingsShortcut> {
        val q = AppSearch.normalize(query).filter { it.isLetterOrDigit() }
        if (q.length < 2) return emptyList()
        fun compact(text: String) = AppSearch.normalize(text).filter { it.isLetterOrDigit() }
        return ALL.mapNotNull { shortcut ->
            val tier = when {
                compact(shortcut.title).contains(q) -> 0
                shortcut.keywords.any { compact(it).contains(q) } -> 1
                else -> return@mapNotNull null
            }
            tier to shortcut
        }.sortedBy { it.first }.take(4).map { it.second }
    }
}
