package dev.aura.launcher.data.model

data class AuraSettings(
    val gridColumns:      Int     = 4,
    val darkThemeMode:    String  = "system",        // "system" | "light" | "dark"
    val notificationDots: Boolean = false,
    val swipeDownAction:  String  = "notifications",
    val doubleTapAction:  String  = "none",
    val colorTheme:       String  = "dynamic",       // see AuraPaletteEntry.key
    val activeDockGroup:  Int     = 0,               // 0..2, which 4-slot group is shown at center
    val showGlance:       Boolean = true,            // Aura Glance (time and date) on Home
    val wallpaperScrim:   Boolean = true,            // soft scrim behind Home for label contrast
    val searchShortcuts:  Boolean = true             // settings pages and app shortcuts in search
)
