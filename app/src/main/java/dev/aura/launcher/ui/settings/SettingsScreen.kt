package dev.aura.launcher.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.aura.launcher.BuildConfig
import dev.aura.launcher.service.NotificationDotService
import dev.aura.launcher.ui.home.AuraEvent
import dev.aura.launcher.ui.home.AuraUiState
import dev.aura.launcher.ui.theme.GlassSurface
import dev.aura.launcher.ui.theme.AURA_PALETTES
import dev.aura.launcher.update.AppUpdaterCard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search

@Composable
fun SettingsScreen(
    state:   AuraUiState,
    onEvent: (AuraEvent) -> Unit
) {
    var showGestures by remember { mutableStateOf(false) }

    BackHandler(enabled = showGestures) { showGestures = false }

    AnimatedContent(
        targetState = showGestures,
        transitionSpec = {
            if (targetState) {
                slideInHorizontally { it } + fadeIn() togetherWith slideOutHorizontally { -it / 3 } + fadeOut()
            } else {
                slideInHorizontally { -it / 3 } + fadeIn() togetherWith slideOutHorizontally { it } + fadeOut()
            }
        },
        label = "settings_nav"
    ) { gestures ->
        if (gestures) {
            GestureSettingsScreen(state = state, onEvent = onEvent, onBack = { showGestures = false })
        } else {
            SettingsContent(state = state, onEvent = onEvent, onOpenGestures = { showGestures = true })
        }
    }
}

@Composable
private fun SettingsContent(
    state:          AuraUiState,
    onEvent:        (AuraEvent) -> Unit,
    onOpenGestures: () -> Unit
) {
    val settings = state.settings
    var showAbout by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // Special-access services are only enabled in the optional full build.
    val notifAccessGranted = if (BuildConfig.SPECIAL_ACCESS_FEATURES) {
        val listenerConnected by NotificationDotService.connected.collectAsState()
        listenerConnected || NotificationDotService.isEnabled(context)
    } else false

    // ── About dialog ─────────────────────────────────────────────────────────
    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            icon  = { Icon(Icons.Default.Info, contentDescription = null,
                           tint = MaterialTheme.colorScheme.primary) },
            title = {
                Text("Aura Launcher",
                     style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
            },
            text  = {
                Column {
                    Text(
                        "Version ${dev.aura.launcher.BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold
                        )
                    )
                    Spacer(Modifier.height(10.dp))
                    if (!BuildConfig.SPECIAL_ACCESS_FEATURES) {
                        Text(
                            "PUBLIC DIAGNOSTIC BUILD",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = MaterialTheme.colorScheme.tertiary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Updater and special-access services are disabled for this test build.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Test checklist: find Aura in the app drawer, open it from its icon, " +
                                "try Home / Drawer / Settings, then set Aura as the default Home app.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    Text(
                        "Developed by BorgorNinja",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "A clean, minimal Android home screen launcher " +
                        "built with Jetpack Compose and Material You design " +
                        "principles. Fast, customizable, and open-source.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "github.com/BorgorNinja/aura-launcher",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAbout = false }) { Text("Close") }
            }
        )
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp)
        ) {
            // ── Header ────────────────────────────────────────────────────────
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Icon(Icons.Default.Palette, null,
                     tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Text("Launcher Settings",
                     style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold))
            }

            // ── Hero card ─────────────────────────────────────────────────────
            Card(
                shape  = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.tertiary
                                )
                            )
                        )
                        .padding(24.dp)
                ) {
                    Column {
                        Text("Personalize your space",
                             style = MaterialTheme.typography.titleLarge.copy(
                                 color = Color.White, fontWeight = FontWeight.Bold))
                        Spacer(Modifier.height(4.dp))
                        Text("Tailor your home screen experience\nwith advanced Material You styling.",
                             style = MaterialTheme.typography.bodyMedium.copy(
                                 color = Color.White.copy(alpha = 0.85f)))
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            // ── APPEARANCE ────────────────────────────────────────────────────
            DefaultLauncherCard()
            Spacer(Modifier.height(8.dp))
            SectionHeader("APPEARANCE")

            SettingsGroup {
                SettingsRow(
                    icon     = Icons.Default.DarkMode,
                    title    = "Theme",
                    subtitle = when (settings.darkThemeMode) {
                        "light" -> "Light"
                        "dark"  -> "Dark"
                        else    -> "System default"
                    },
                    onClick  = {
                        val next = when (settings.darkThemeMode) {
                            "system" -> "light"
                            "light"  -> "dark"
                            else     -> "system"
                        }
                        onEvent(AuraEvent.SetDarkTheme(next))
                    }
                )
            }

            Spacer(Modifier.height(16.dp))

            // ── COLOR THEME ───────────────────────────────────────────────────
            SectionHeader("COLOR THEME")

            Card(
                shape    = RoundedCornerShape(20.dp),
                colors   = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Choose a palette",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color      = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Spacer(Modifier.height(12.dp))
                    ColorThemePicker(
                        currentTheme   = settings.colorTheme,
                        onSelectTheme  = { onEvent(AuraEvent.SetColorTheme(it)) }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // ── LAYOUT & FEEL ─────────────────────────────────────────────────
            SectionHeader("LAYOUT & FEEL")

            SettingsGroup {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        verticalAlignment     = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier              = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.GridView, null,
                                     tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(16.dp))
                            Column {
                                Text("Home Screen Grid", style = MaterialTheme.typography.bodyLarge)
                                Text("${settings.gridColumns} columns",
                                     style = MaterialTheme.typography.bodySmall.copy(
                                         color = MaterialTheme.colorScheme.onSurfaceVariant))
                            }
                        }
                    }
                    Slider(
                        value         = settings.gridColumns.toFloat(),
                        onValueChange = { onEvent(AuraEvent.SetGridColumns(it.toInt())) },
                        valueRange    = 3f..6f,
                        steps         = 2,
                        modifier      = Modifier.padding(top = 8.dp)
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(start = 56.dp))

                SettingsRow(
                    icon     = Icons.Default.TouchApp,
                    title    = "Gestures",
                    subtitle = buildString {
                        val sd = when (settings.swipeDownAction) {
                            "notifications" -> "Swipe ↓ Notifications"
                            "camera"        -> "Swipe ↓ Camera"
                            "assistant"     -> "Swipe ↓ Assistant"
                            "lock"          -> "Swipe ↓ Lock screen"
                            else            -> "Swipe ↓ Off"
                        }
                        val dt = when (settings.doubleTapAction) {
                            "clock"     -> "· 2× Clock"
                            "camera"    -> "· 2× Camera"
                            "assistant" -> "· 2× Assistant"
                            "lock"        -> "· 2× Lock screen"
                            else          -> ""
                        }
                        append(sd)
                        if (dt.isNotEmpty()) append("  $dt")
                    },
                    onClick  = onOpenGestures
                )

                HorizontalDivider(modifier = Modifier.padding(start = 56.dp))

                if (BuildConfig.SPECIAL_ACCESS_FEATURES) {
                    SettingsRowToggle(
                        icon     = Icons.Default.Notifications,
                        title    = "Notification Dots",
                        subtitle = "Optional: requires Notification Access permission",
                        checked  = settings.notificationDots,
                        onToggle = { onEvent(AuraEvent.SetNotifDots(it)) }
                    )
                } else {
                    Text(
                        "Notification dots are omitted from the public build to keep special-access permissions out of the installable APK.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                    )
                }
            }

            // Notification Access banner — only when dots are on but access isn't granted
            if (BuildConfig.SPECIAL_ACCESS_FEATURES && settings.notificationDots && !notifAccessGranted) {
                Spacer(Modifier.height(8.dp))
                Card(
                    shape    = RoundedCornerShape(16.dp),
                    colors   = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Info, null,
                                tint     = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Notification Access Needed",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color      = MaterialTheme.colorScheme.onTertiaryContainer))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "To show dots on app icons, allow Aura Launcher in Notification Access settings. " +
                            "Aura only checks which apps have active notifications; it doesn't store or send their content.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f))
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = { NotificationDotService.openSettings(context) }) {
                            Text("Open Notification Access")
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // ── HOME (handoff §6B.1) ──────────────────────────────────────────
            SectionHeader("HOME")

            SettingsGroup {
                SettingsRowToggle(
                    icon     = Icons.Default.Home,
                    title    = "Show Home icon labels",
                    subtitle = "App names under Home icons",
                    checked  = settings.showHomeLabels,
                    onToggle = { onEvent(AuraEvent.SetShowHomeLabels(it)) }
                )
                SettingsRowToggle(
                    icon     = Icons.Default.Widgets,
                    title    = "−1 Aura Shelf",
                    subtitle = "Leftmost widget page, left of Home",
                    checked  = settings.shelfEnabled,
                    onToggle = { onEvent(AuraEvent.SetShelfEnabled(it)) }
                )
                SettingsRowToggle(
                    icon     = Icons.Default.Lock,
                    title    = "Lock Home layout",
                    subtitle = "Prevent moving or removing Home items",
                    checked  = settings.lockLayout,
                    onToggle = { onEvent(AuraEvent.SetLockLayout(it)) }
                )
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.GridView, null,
                                 tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text("Home Icon Size", style = MaterialTheme.typography.bodyLarge)
                            Text("${(settings.homeIconSize * 100).toInt()}%",
                                 style = MaterialTheme.typography.bodySmall.copy(
                                     color = MaterialTheme.colorScheme.onSurfaceVariant))
                        }
                    }
                    Slider(
                        value         = settings.homeIconSize,
                        onValueChange = { onEvent(AuraEvent.SetHomeIconSize(it)) },
                        valueRange    = 0.8f..1.3f,
                        steps         = 9,
                        modifier      = Modifier.padding(top = 8.dp)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // ── AT-A-GLANCE (handoff §6B.2) ───────────────────────────────────
            SectionHeader("AT-A-GLANCE")

            SettingsGroup {
                SettingsRowToggle(
                    icon     = Icons.Default.Home,
                    title    = "Aura Glance",
                    subtitle = "Time and date at the top of Home",
                    checked  = settings.showGlance,
                    onToggle = { onEvent(AuraEvent.SetShowGlance(it)) }
                )
                SettingsRowToggle(
                    icon     = Icons.Default.Alarm,
                    title    = "Next Alarm",
                    subtitle = "Chip when an alarm is set for the next 24 hours",
                    checked  = settings.nextAlarm,
                    onToggle = { onEvent(AuraEvent.SetNextAlarm(it)) }
                )
                SettingsRowToggle(
                    icon     = Icons.Default.BatteryFull,
                    title    = "Battery & Charge ETA",
                    subtitle = "Battery level and time to full",
                    checked  = settings.batteryEta,
                    onToggle = { onEvent(AuraEvent.SetBatteryEta(it)) }
                )
                SettingsRowToggle(
                    icon     = Icons.Default.MusicNote,
                    title    = "Audio Media",
                    subtitle = "Indicator while audio is playing",
                    checked  = settings.audioMedia,
                    onToggle = { onEvent(AuraEvent.SetAudioMedia(it)) }
                )
                SettingsRowToggle(
                    icon     = Icons.Default.Schedule,
                    title    = "24-Hour Clock",
                    subtitle = "Use 24-hour format in Aura Glance",
                    checked  = settings.use24HourClock,
                    onToggle = { onEvent(AuraEvent.SetUse24HourClock(it)) }
                )
                if (BuildConfig.SPECIAL_ACCESS_FEATURES) {
                    SettingsRowToggle(
                        icon     = Icons.Default.Notifications,
                        title    = "Notification Summary",
                        subtitle = "Show an active-notification count on the −1 Shelf",
                        checked  = settings.unreadSummary,
                        onToggle = { onEvent(AuraEvent.SetUnreadSummary(it)) }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // ── DOCK (handoff §6B.3) ──────────────────────────────────────────
            SectionHeader("DOCK")

            SettingsGroup {
                SettingsRowToggle(
                    icon     = Icons.Default.GridView,
                    title    = "Tri-Dock",
                    subtitle = "Three Dock groups, swipe between them",
                    checked  = settings.triDockEnabled,
                    onToggle = { onEvent(AuraEvent.SetTriDockEnabled(it)) }
                )
                SettingsRow(
                    icon     = Icons.Default.Apps,
                    title    = "Dock Columns",
                    subtitle = "${settings.dockColumns} columns",
                    onClick  = {
                        onEvent(AuraEvent.SetDockColumns(if (settings.dockColumns >= 5) 4 else 5))
                    }
                )
                SettingsRowToggle(
                    icon     = Icons.Default.Palette,
                    title    = "Glass Dock Capsule",
                    subtitle = "Translucent capsule behind the Dock",
                    checked  = settings.dockGlassCapsule,
                    onToggle = { onEvent(AuraEvent.SetDockGlassCapsule(it)) }
                )
                SettingsRowToggle(
                    icon     = Icons.Default.Home,
                    title    = "Show Dock labels",
                    subtitle = "App names under Dock icons",
                    checked  = settings.showDockLabels,
                    onToggle = { onEvent(AuraEvent.SetShowDockLabels(it)) }
                )
                SettingsRowToggle(
                    icon     = Icons.Default.Star,
                    title    = "Smart Vacant Fill",
                    subtitle = "Suggest an app for empty Dock slots",
                    checked  = settings.smartVacantFill,
                    onToggle = { onEvent(AuraEvent.SetSmartVacantFill(it)) }
                )
            }

            Spacer(Modifier.height(16.dp))

            // ── APP DRAWER & SEARCH (handoff §6B.4) ──────────────────────────
            SectionHeader("APP DRAWER & SEARCH")

            SettingsGroup {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Search, null,
                                 tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text("Drawer Columns", style = MaterialTheme.typography.bodyLarge)
                            Text("${settings.drawerColumns} columns",
                                 style = MaterialTheme.typography.bodySmall.copy(
                                     color = MaterialTheme.colorScheme.onSurfaceVariant))
                        }
                    }
                    Slider(
                        value         = settings.drawerColumns.toFloat(),
                        onValueChange = { onEvent(AuraEvent.SetDrawerColumns(it.toInt())) },
                        valueRange    = 3f..6f,
                        steps         = 2,
                        modifier      = Modifier.padding(top = 8.dp)
                    )
                }
                SettingsRowToggle(
                    icon     = Icons.Default.Star,
                    title    = "Suggested Apps Row",
                    subtitle = "Frecency suggestions at the top of the Drawer",
                    checked  = settings.suggestedRow,
                    onToggle = { onEvent(AuraEvent.SetSuggestedRow(it)) }
                )
                SettingsRowToggle(
                    icon     = Icons.Default.Check,
                    title    = "Deduplicate Dock Apps",
                    subtitle = "Keep Dock apps out of the suggestion row",
                    checked  = settings.deduplicateDock,
                    onToggle = { onEvent(AuraEvent.SetDeduplicateDock(it)) }
                )
                SettingsRowToggle(
                    icon     = Icons.Default.Apps,
                    title    = "Category Chips",
                    subtitle = "Filter chips by app category in the Drawer",
                    checked  = settings.categoryChips,
                    onToggle = { onEvent(AuraEvent.SetCategoryChips(it)) }
                )
                SettingsRow(
                    icon     = Icons.Default.Search,
                    title    = "Search Bar Position",
                    subtitle = when (settings.searchBarPosition) {
                        "top" -> "Top of the Drawer"
                        else  -> "Bottom of the Drawer (thumb reach)"
                    },
                    onClick  = {
                        onEvent(AuraEvent.SetSearchBarPosition(
                            if (settings.searchBarPosition == "top") "bottom" else "top"))
                    }
                )
                SettingsRowToggle(
                    icon     = Icons.Default.TouchApp,
                    title    = "Auto-Open Keyboard",
                    subtitle = "Focus search when the Drawer opens by swiping up",
                    checked  = settings.autoOpenKeyboardOnSwipeUp,
                    onToggle = { onEvent(AuraEvent.SetAutoOpenKeyboardOnSwipeUp(it)) }
                )
                SettingsRowToggle(
                    icon     = Icons.Default.Settings,
                    title    = "Math & Settings Search",
                    subtitle = "Inline calculator results and Settings shortcuts",
                    checked  = settings.mathAndSettingsSearch,
                    onToggle = { onEvent(AuraEvent.SetMathAndSettingsSearch(it)) }
                )
                SettingsRow(
                    icon     = Icons.Default.DeleteOutline,
                    title    = "Reset Frecency Stats",
                    subtitle = "Clear launch counts used for suggestions",
                    onClick  = { onEvent(AuraEvent.ResetFrecencyStats) }
                )
            }

            Spacer(Modifier.height(16.dp))

            // ── SYSTEM ────────────────────────────────────────────────────────
            SectionHeader("HOME & SEARCH")

            SettingsGroup {
                SettingsRowToggle(
                    icon     = Icons.Default.Palette,
                    title    = "Wallpaper scrim",
                    subtitle = "Soft tint behind Home for label contrast",
                    checked  = state.settings.wallpaperScrim,
                    onToggle = { onEvent(AuraEvent.SetWallpaperScrim(it)) }
                )
                SettingsRowToggle(
                    icon     = Icons.Default.Search,
                    title    = "Search shortcuts",
                    subtitle = "Settings pages and app shortcuts in search",
                    checked  = state.settings.searchShortcuts,
                    onToggle = { onEvent(AuraEvent.SetSearchShortcuts(it)) }
                )
            }

            SectionHeader("SYSTEM")

            SettingsGroup {
                SettingsRow(
                    icon     = Icons.Default.Info,
                    title    = "About Aura Launcher",
                    subtitle = "Version ${dev.aura.launcher.BuildConfig.VERSION_NAME} · by BorgorNinja",
                    onClick  = { showAbout = true }
                )
            }

            Spacer(Modifier.height(12.dp))
            if (BuildConfig.SPECIAL_ACCESS_FEATURES) {
                AppUpdaterCard()
            } else {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("App Updates", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "In-app APK updates are temporarily disabled in this diagnostic public build. " +
                                "Download verified releases directly from the Aura Launcher GitHub repository.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            Card(
                shape  = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clickable { onEvent(AuraEvent.PickWallpaper) }
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("Change Wallpaper",
                         style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Spacer(Modifier.height(4.dp))
                    Text("Tap to open the system wallpaper picker.",
                         style = MaterialTheme.typography.bodySmall.copy(
                             color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)))
                }
            }
        }
    }
}

// ── Color theme picker ────────────────────────────────────────────────────────

@Composable
internal fun ColorThemePicker(
    currentTheme:  String,
    onSelectTheme: (String) -> Unit
) {
    val rows = AURA_PALETTES.chunked(3)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { rowItems ->
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { palette ->
                    val selected = currentTheme == palette.key
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier            = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectTheme(palette.key) }
                            .padding(vertical = 8.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier         = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(palette.swatchColor)
                                .then(
                                    if (selected)
                                        Modifier.border(
                                            3.dp,
                                            MaterialTheme.colorScheme.onBackground,
                                            CircleShape
                                        )
                                    else Modifier
                                )
                        ) {
                            if (selected) {
                                Icon(
                                    Icons.Default.Check, null,
                                    tint     = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            palette.label,
                            style     = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color      = if (selected) MaterialTheme.colorScheme.primary
                                             else MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            textAlign = TextAlign.Center,
                            maxLines  = 1
                        )
                    }
                }
                // Pad incomplete last row
                repeat(3 - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

// ── Helpers ───────────────────────────────────────────────────────────────────

@Composable
private fun SectionHeader(text: String) {
    Text(
        text     = text,
        style    = MaterialTheme.typography.labelSmall.copy(
            color      = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        ),
        modifier = Modifier.padding(start = 24.dp, bottom = 8.dp)
    )
}

@Composable
private fun SettingsGroup(content: @Composable () -> Unit) {
    GlassSurface(
        shape    = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
    ) {
        // Surface lays out its content in a Box. A Column is required here so
        // multiple settings rows/dividers stack vertically instead of overlapping.
        Column { content() }
    }
}

@Composable
private fun SettingsRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title,    style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant))
        }
        Text("›", style = MaterialTheme.typography.titleLarge.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant))
    }
}

@Composable
private fun SettingsRowToggle(
    icon:     ImageVector,
    title:    String,
    subtitle: String,
    checked:  Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title,    style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant))
        }
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}
