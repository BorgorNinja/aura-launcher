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
    val searchShortcuts:  Boolean = true,            // settings pages and app shortcuts in search
    // ── Home (handoff §6B.1) ──────────────────────────────────────────────
    val showHomeLabels:   Boolean = true,            // app names under Home icons
    val shelfEnabled:     Boolean = true,            // -1 Aura Shelf page
    val lockLayout:       Boolean = false,           // prevent Home layout edits/moves
    val homeIconSize:     Float   = 1.0f,            // Home icon scale (1.0 = default size)
    // ── At-a-Glance (handoff §6B.2; showGlance above is the master toggle) ──
    val nextAlarm:        Boolean = true,            // next-alarm chip
    val batteryEta:       Boolean = true,            // battery / charge-ETA chip
    val audioMedia:       Boolean = true,            // audio-output chip
    val unreadSummary:    Boolean = true,            // full flavor: RAM-only notification count
    val use24HourClock:   Boolean = false,           // 24h vs 12h Glance clock
    // ── Dock (handoff §6B.3) ──────────────────────────────────────────────
    val triDockEnabled:   Boolean = true,            // 3-group tri-dock vs single dock
    val dockColumns:      Int     = 4,               // 4 | 5 slots per dock group
    val dockGlassCapsule: Boolean = true,            // glass capsule background vs bare
    val showDockLabels:   Boolean = false,           // app names under dock icons
    val smartVacantFill:  Boolean = true,            // suggest an app for vacant dock slots
    // ── App Drawer & Search (handoff §6B.4) ───────────────────────────────
    // Default tracks gridColumns (SettingsRepository falls back to it) until set explicitly.
    val drawerColumns:    Int     = 4,               // 3..6, independent of Home gridColumns
    val suggestedRow:     Boolean = true,            // frecency suggestions at the top of the Drawer
    val deduplicateDock:  Boolean = true,            // keep active-dock apps out of the suggested row
    val categoryChips:    Boolean = false,           // category filter chips in the Drawer
    val searchBarPosition: String = "bottom",        // "bottom" | "top"
    val autoOpenKeyboardOnSwipeUp: Boolean = false,  // focus search input when the Drawer opens
    val mathAndSettingsSearch:    Boolean = true     // inline calculator + Settings deep-links in search
)
