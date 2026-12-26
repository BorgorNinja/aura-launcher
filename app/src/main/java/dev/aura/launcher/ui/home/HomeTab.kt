package dev.aura.launcher.ui.home

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import dev.aura.launcher.ui.animation.LauncherAnimations
import dev.aura.launcher.ui.animation.LocalAuraAnimatedVisibilityScope
import dev.aura.launcher.ui.animation.auraSearchSharedBounds
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.content.ContextCompat
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.abs
import dev.aura.launcher.BuildConfig
import dev.aura.launcher.data.model.AppInfo
import dev.aura.launcher.data.model.AuraSettings
import dev.aura.launcher.service.LockScreenService
import dev.aura.launcher.ui.theme.GlassSurface
import dev.aura.launcher.ui.navigation.NavigationTab
import dev.aura.launcher.ui.util.NotificationDot
import dev.aura.launcher.ui.util.rememberAppIcon
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import dev.aura.launcher.util.LocalLightWallpaper
import dev.aura.launcher.util.LightWallpaperLabel
import dev.aura.launcher.util.LightWallpaperLabelShadow

// ─── Gesture action executor ──────────────────────────────────────────────────

// Only the full flavor can open the shade, and only through the accessibility
// service's GLOBAL_ACTION_NOTIFICATIONS. The public build has no public API for
// it, so it does nothing there (the option is also hidden in gesture settings).
fun expandNotificationPanel(context: Context) {
    if (BuildConfig.SPECIAL_ACCESS_FEATURES) LockScreenService.expandNotifications()
}

fun executeGestureAction(context: Context, action: String) {
    when (action) {
        "notifications" -> expandNotificationPanel(context)
        "lock"          -> if (BuildConfig.SPECIAL_ACCESS_FEATURES) LockScreenService.lock() else Unit
        "camera"        -> runCatching {
            context.startActivity(
                Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        "clock"         -> runCatching {
            context.startActivity(
                Intent(AlarmClock.ACTION_SHOW_ALARMS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        "assistant"     -> runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VOICE_COMMAND)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

// ─── HomeTab ──────────────────────────────────────────────────────────────────

@Composable
fun HomeTab(
    state: AuraUiState,
    onEvent: (AuraEvent) -> Unit,
    searchPillVisible: Boolean = state.selectedTab != NavigationTab.APPS
) {
    val context         = LocalContext.current
    val settings        = state.settings
    var showHomeMenu by remember { mutableStateOf(false) }
    var openFolder by remember { mutableStateOf<Int?>(null) }
    var showStyleSheet by remember { mutableStateOf(false) }
    val inPlacementMode = state.pendingDockAdd != null
    val currentSettings by rememberUpdatedState(settings)
    val currentInPlacement by rememberUpdatedState(inPlacementMode)

    BackHandler(enabled = inPlacementMode) { onEvent(AuraEvent.CancelDockAdd) }
    BackHandler(enabled = state.pendingHomeAdd != null || state.movingHomeIndex != null) {
        onEvent(AuraEvent.CancelHomeEdit)
    }

    // Empty-canvas long-press (handoff §4): Home subtly recedes (0.94f) behind the
    // hidden menu. The animated value is read only inside graphicsLayer below.
    val homeMenuScale by animateFloatAsState(
        targetValue   = if (showHomeMenu) 0.94f else 1f,
        animationSpec = spring(0.88f, 480f), // HomeSheetSpring (handoff §7)
        label         = "home_menu_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput("doubletap") {
                // Swipes are handled by the shell (MainScreen), so only taps live here.
                detectTapGestures(
                    onDoubleTap = { executeGestureAction(context, currentSettings.doubleTapAction) },
                    onLongPress = { if (!currentInPlacement) showHomeMenu = true }
                )
            }
    ) {
        Column(
            modifier            = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .graphicsLayer {
                    scaleX = homeMenuScale
                    scaleY = homeMenuScale
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Aura Glance: time and date, top left.
            if (state.settings.showGlance) {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                    AuraGlance(state.settings)
                }
            }

            if (inPlacementMode) {
                PlacementBanner(appName = state.pendingDockAdd?.label ?: "")
                Spacer(Modifier.height(8.dp))
            }
            if (state.pendingHomeAdd != null) {
                HomeEditBanner(
                    text     = "Tap a spot for ${state.pendingHomeAdd?.label.orEmpty()}",
                    onCancel = { onEvent(AuraEvent.CancelHomeEdit) }
                )
                Spacer(Modifier.height(8.dp))
            }
            state.movingHomeIndex?.let { moving ->
                HomeEditBanner(
                    text           = "Tap a spot to move it",
                    onCancel       = { onEvent(AuraEvent.CancelHomeEdit) },
                    secondaryLabel = "Remove",
                    onSecondary    = { onEvent(AuraEvent.RemoveHomeCell(moving)) }
                )
                Spacer(Modifier.height(8.dp))
            }

            HomeGrid(
                cells        = state.homeCells,
                columns      = state.settings.gridColumns,
                apps         = state.apps,
                pm           = context.packageManager,
                editing      = state.pendingHomeAdd != null || state.movingHomeIndex != null,
                movingIndex  = state.movingHomeIndex,
                onTap        = { onEvent(AuraEvent.TapHomeCell(it)) },
                onLaunch     = { onEvent(AuraEvent.Launch(it)) },
                onLongPress  = { if (!state.settings.lockLayout) onEvent(AuraEvent.BeginMoveHome(it)) },
                onOpenFolder = { openFolder = it },
                showLabels   = state.settings.showHomeLabels,
                iconScale    = state.settings.homeIconSize,
                onLongPressEmpty = { if (!inPlacementMode && !state.settings.lockLayout) showHomeMenu = true },
                modifier     = Modifier.weight(1f).fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))

            val group = if (state.settings.triDockEnabled) {
                state.settings.activeDockGroup.coerceIn(0, DOCK_GROUPS - 1)
            } else 0

            // Hoist PackageManager here: one LocalContext lookup for every dock slot.
            val pm = LocalContext.current.packageManager
            DockRow(
                slots                 = state.dockSlots,
                apps                  = state.apps,
                activeGroup           = group,
                pendingAdd            = state.pendingDockAdd,
                notifiedPackages      = state.notifiedPackages,
                pm                    = pm,
                showLabels            = state.settings.showDockLabels,
                smartVacantFill       = state.settings.smartVacantFill,
                dockColumns           = state.settings.dockColumns,
                triDockEnabled        = state.settings.triDockEnabled,
                dockGlassCapsule      = state.settings.dockGlassCapsule,
                onLaunch              = { onEvent(AuraEvent.Launch(it)) },
                onRemoveFromDock      = { absIndex -> onEvent(AuraEvent.RemoveFromDock(absIndex)) },
                onSlotTap             = { slotInGroup -> onEvent(AuraEvent.PlaceDockApp(slotInGroup)) },
                onRotateGroup         = { delta -> onEvent(AuraEvent.RotateDockGroup(delta)) },
                onPinSuggestion       = { app, slotInGroup ->
                    // StartDockAdd updates state synchronously, so PlaceDockApp sees it.
                    onEvent(AuraEvent.StartDockAdd(app))
                    onEvent(AuraEvent.PlaceDockApp(slotInGroup))
                },
                onLongPressBackground = { onEvent(AuraEvent.PickWallpaper) }
            )

            // Search sits under the dock, within thumb reach. Opening the drawer is
            // all this file can do: focusing the drawer's input / showing the keyboard
            // must happen in DrawerScreen where the field lives (cross-file dependency).
            if (!inPlacementMode) {
                Spacer(Modifier.height(12.dp))
                AnimatedVisibility(
                    visible = searchPillVisible,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    CompositionLocalProvider(LocalAuraAnimatedVisibilityScope provides this) {
                        SearchPill(
                            onClick  = { onEvent(AuraEvent.SelectTab(NavigationTab.APPS)) },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        openFolder?.let { index ->
            state.homeCells.getOrNull(index)?.takeIf { it.isFolder }?.let { cell ->
                FolderSheet(
                    cell      = cell,
                    apps      = state.apps,
                    pm        = context.packageManager,
                    onDismiss = { openFolder = null },
                    onLaunch  = { pkg -> openFolder = null; onEvent(AuraEvent.Launch(pkg)) },
                    onRemove  = { pkg ->
                        onEvent(AuraEvent.RemoveFromFolder(index, pkg))
                        if (cell.packages.size <= 1) openFolder = null
                    }
                )
            }
        }
        if (showStyleSheet) {
            StyleSheet(state = state, onEvent = onEvent, onDismiss = { showStyleSheet = false })
        }

        if (showHomeMenu) {
            HomeActionSheet(
                onDismiss    = { showHomeMenu = false },
                onCustomize = { showHomeMenu = false; showStyleSheet = true },
                showWidgetsRow = state.settings.shelfEnabled,
                onWidgets    = { showHomeMenu = false; onEvent(AuraEvent.SelectTab(NavigationTab.WIDGETS)) },
                onSettings   = { showHomeMenu = false; onEvent(AuraEvent.SelectTab(NavigationTab.SETTINGS)) }
            )
        }
    }
}

/** Opened by a long-press on empty Home. Holds the actions that used to live on the nav bar. */
@Composable
private fun HomeActionSheet(
    onDismiss:   () -> Unit,
    onCustomize: () -> Unit,
    onWidgets:   () -> Unit,
    onSettings:  () -> Unit,
    showWidgetsRow: Boolean = true
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            SheetRow(Icons.Default.Palette,  "Customize · Wallpaper & Style", onCustomize)
            if (showWidgetsRow) SheetRow(Icons.Default.Widgets,  "Widgets (−1 Aura Shelf)",        onWidgets)
            SheetRow(Icons.Default.Settings, "Home Settings",                  onSettings)
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SheetRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

// ─── Placement mode banner ────────────────────────────────────────────────────

@Composable
private fun PlacementBanner(appName: String) {
    Surface(
        shape          = RoundedCornerShape(20.dp),
        color          = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
        tonalElevation = 4.dp,
        modifier       = Modifier.padding(horizontal = 24.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier            = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Text(
                text  = "Adding \u201c$appName\u201d to Dock",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text      = "Tap a glowing slot to place it, or press Back to cancel.",
                style     = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                ),
                textAlign = TextAlign.Center
            )
        }
    }
}

// ─── Search pill ──────────────────────────────────────────────────────────────

@Composable
private fun SearchPill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassSurface(
        onClick  = onClick,
        shape    = RoundedCornerShape(50),
        modifier = modifier.fillMaxWidth().height(52.dp).auraSearchSharedBounds()
    ) {
        Row(
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
            modifier              = Modifier.padding(horizontal = 16.dp)
        ) {
            Icon(
                imageVector        = Icons.Default.Search,
                contentDescription = null,
                tint               = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text  = "Search apps & shortcuts",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ─── Clock ────────────────────────────────────────────────────────────────────

/**
 * Aura Glance: time and date at the top left, plus the offline public-SDK chips
 * (handoff §5C, preview `#glance-chips`): next alarm, battery %, audio indicator.
 * It redraws on the system's minute tick (ACTION_TIME_TICK) and on time/timezone,
 * battery and power-save changes, so there is no polling loop. Chip inputs that
 * need a binder call (next alarm, charge ETA, music activity) are re-read only
 * when [now] ticks, via remember(now) — never per frame. Formatters are created
 * once per composition, because building locale data on every update is expensive.
 * All APIs are public SDK with 0 permissions (Play-Protect-clean for `public`).
 */
@Composable
private fun AuraGlance(settings: AuraSettings) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(Date()) }
    var batteryPct by remember { mutableStateOf<Int?>(null) }
    var batteryStatus by remember { mutableStateOf(BatteryManager.BATTERY_STATUS_UNKNOWN) }
    var powerSave by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        val powerManager = context.getSystemService(PowerManager::class.java)
        powerSave = powerManager?.isPowerSaveMode == true
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val evt = intent ?: return
                when (evt.action) {
                    Intent.ACTION_BATTERY_CHANGED -> {
                        val level = evt.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                        val scale = evt.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                        if (level >= 0 && scale > 0) batteryPct = level * 100 / scale
                        batteryStatus = evt.getIntExtra(
                            BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN
                        )
                    }
                    PowerManager.ACTION_POWER_SAVE_MODE_CHANGED ->
                        powerSave = powerManager?.isPowerSaveMode == true
                    else -> now = Date()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        val sticky = ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        // ACTION_BATTERY_CHANGED is sticky: seed level/status without waiting for a change.
        sticky?.let { intent ->
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) batteryPct = level * 100 / scale
            batteryStatus = intent.getIntExtra(
                BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN
            )
        }
        onDispose { context.unregisterReceiver(receiver) }
    }

    val timeFmt = remember(settings.use24HourClock, java.util.TimeZone.getDefault().id) {
        SimpleDateFormat(if (settings.use24HourClock) "HH:mm" else "h:mm a", Locale.getDefault())
    }
    val dateFmt = remember(java.util.TimeZone.getDefault().id) { SimpleDateFormat("EEEE, MMM d", Locale.getDefault()) }

    // Next alarm within 24h (AlarmManager.getNextAlarmClock, 0 permissions).
    val alarmInfo = remember(now) {
        runCatching { context.getSystemService(AlarmManager::class.java)?.nextAlarmClock }
            .getOrNull()
            ?.takeIf { it.triggerTime in (now.time until now.time + 86_400_000L) }
    }
    val charging = batteryStatus == BatteryManager.BATTERY_STATUS_CHARGING ||
        batteryStatus == BatteryManager.BATTERY_STATUS_FULL
    // Charge ETA while charging (runCatching keeps older/OEM builds safe).
    val chargeEta = remember(now, charging) {
        if (!charging || android.os.Build.VERSION.SDK_INT < 28) null else runCatching {
            context.getSystemService(BatteryManager::class.java)?.computeChargeTimeRemaining()
        }.getOrNull()?.takeIf { it > 0 }?.let { ms ->
            val totalMin = ms / 60_000L
            val hours = totalMin / 60
            val mins = totalMin % 60
            if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
        }
    }
    // Audio indicator (AudioManager.isMusicActive, 0 permissions). Re-read on tick.
    val musicActive = remember(now) {
        runCatching { context.getSystemService(AudioManager::class.java)?.isMusicActive }
            .getOrNull() == true
    }

    val light = LocalLightWallpaper.current
    // Mirror HomeGrid label contrast: dark text + white halo on light wallpapers,
    // white + black shadow on dark ones (was onBackground, at odds with both).
    val glanceColor = if (light) LightWallpaperLabel else Color.White
    val shadow = if (light) LightWallpaperLabelShadow
        else Shadow(color = Color.Black.copy(alpha = 0.35f), blurRadius = 4f)

    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text  = timeFmt.format(now),
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.Light,
                color      = glanceColor,
                shadow     = shadow
            )
        )
        Text(
            text  = dateFmt.format(now),
            style = MaterialTheme.typography.titleSmall.copy(
                color  = glanceColor.copy(alpha = 0.72f),
                shadow = shadow
            )
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier              = Modifier.padding(top = 6.dp)
        ) {
            if (settings.nextAlarm) alarmInfo?.let { info ->
                GlanceChip(
                    text    = "\u23F0 ${timeFmt.format(Date(info.triggerTime))}",
                    color   = glanceColor,
                    shadow  = shadow,
                    light   = light,
                    onClick = info.showIntent?.let { pending -> { runCatching { pending.send() } } }
                )
            }
            if (settings.batteryEta) batteryPct?.let { pct ->
                val label = buildString {
                    append(if (charging) "\u26A1 " else "\uD83D\uDD0B ")
                    append("$pct%")
                    chargeEta?.let { append(" \u00B7 $it") }
                    if (powerSave) append(" \u00B7 Saver")
                }
                GlanceChip(label, glanceColor, shadow, light, onClick = null)
            }
            if (settings.audioMedia && musicActive) {
                GlanceChip("\uD83C\uDFA7 Audio on", glanceColor, shadow, light, onClick = null)
            }
        }
    }
}

/** One Aura Glance chip: translucent pill over the wallpaper, tap target only for the alarm. */
@Composable
private fun GlanceChip(
    text:    String,
    color:   Color,
    shadow:  Shadow,
    light:   Boolean,
    onClick: (() -> Unit)?
) {
    Surface(
        shape   = RoundedCornerShape(50),
        color   = if (light) Color.White.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.28f),
        border  = BorderStroke(
            1.dp,
            if (light) Color.Black.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.18f)
        ),
        modifier = Modifier.then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
    ) {
        Text(
            text     = text,
            style    = MaterialTheme.typography.labelSmall.copy(color = color, shadow = shadow),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

private const val DOCK_GROUPS = 3
private const val DOCK_SLOTS_PER_GROUP = 5

/**
 * Keeps dock drags inside the dock. The dock consumes whatever horizontal movement
 * its own pager leaves over, so swiping the dock never flips the Home pager. Vertical
 * movement is passed up, so a swipe up still reaches the drawer.
 */
private val DockHorizontalLock = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        Offset(available.x, 0f)
}

/**
 * The dock: a detached glass capsule holding three groups of up to five slots.
 * Each group is one page; the 4/5-column preference controls visible positions.
 * The pager follows the active group from settings, and a settled swipe rotates it.
 */
@Composable
private fun DockRow(
    slots:                 List<AppInfo?>,   // canonical 15 slots: three groups of five
    apps:                  List<AppInfo>,    // for smart vacant-slot suggestions (group 0)
    activeGroup:           Int,
    pendingAdd:            AppInfo?,
    notifiedPackages:      Set<String>,
    pm:                    PackageManager,
    showLabels:            Boolean,
    smartVacantFill:       Boolean,
    dockColumns:           Int,
    triDockEnabled:        Boolean,
    dockGlassCapsule:      Boolean,
    onLaunch:              (String) -> Unit,
    onRemoveFromDock:      (Int) -> Unit,    // absolute slot index
    onSlotTap:             (Int) -> Unit,    // slot index within the group being placed into
    onRotateGroup:         (Int) -> Unit,
    onPinSuggestion:       (AppInfo, Int) -> Unit, // app, slot index within group 0
    onLongPressBackground: () -> Unit
) {
    val visibleColumns = dockColumns.coerceIn(4, DOCK_SLOTS_PER_GROUP)
    val dockPager = rememberPagerState(
        initialPage = if (triDockEnabled) activeGroup.coerceIn(0, DOCK_GROUPS - 1) else 0
    ) { if (triDockEnabled) DOCK_GROUPS else 1 }

    LaunchedEffect(activeGroup, triDockEnabled) {
        if (triDockEnabled && !dockPager.isScrollInProgress && dockPager.currentPage != activeGroup) {
            dockPager.animateScrollToPage(activeGroup)
        }
    }
    val currentActiveGroup by rememberUpdatedState(activeGroup)
    LaunchedEffect(dockPager) {
        snapshotFlow { dockPager.settledPage }.collect { page ->
            if (page != currentActiveGroup) onRotateGroup(page - currentActiveGroup)
        }
    }

    // Dots appear only when there is more than one group to move between.
    val populatedGroups = (0 until DOCK_GROUPS).count { group ->
        (0 until DOCK_SLOTS_PER_GROUP).any { slot ->
            slots.getOrNull(group * DOCK_SLOTS_PER_GROUP + slot) != null
        }
    }
    val showDots = triDockEnabled && (populatedGroups > 1 || activeGroup != 0)

    // Smart vacant-slot suggestions for group 0 only (handoff §4): the frecency
    // leaders (launchCount desc, then label) that are not docked in any group,
    // one per vacant slot. Tap launches; long-press pins (preview smart slot).
    // Recomputed only when slots/apps change — not per frame.
    val group0Suggestions = remember(slots, apps, smartVacantFill) {
        if (!smartVacantFill) {
            emptyList<AppInfo>()
        } else {
            val docked = slots.mapNotNull { it?.packageName }.toSet()
            val vacant = (0 until visibleColumns).count { slot ->
                slots.getOrNull(slot) == null
            }
            apps.filter { it.packageName !in docked }
                .sortedWith(compareByDescending<AppInfo> { it.launchCount }.thenBy { it.label })
                .take(vacant)
        }
    }

    GlassSurface(
        glass    = dockGlassCapsule,
        shape    = if (dockGlassCapsule) RoundedCornerShape(28.dp) else RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .nestedScroll(DockHorizontalLock)
            .combinedClickable(
                onClick     = {},
                onLongClick = if (pendingAdd == null) onLongPressBackground else null
            )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier            = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            if (showDots) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment     = Alignment.CenterVertically,
                    modifier              = Modifier.padding(bottom = 8.dp)
                ) {
                    for (i in 0 until DOCK_GROUPS) {
                        val isCurrent = i == activeGroup
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .size(if (isCurrent) 6.dp else 4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isCurrent) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                )
                                .clickable {
                                    if (i != activeGroup) onRotateGroup(i - activeGroup)
                                }
                        )
                    }
                }
            }

            HorizontalPager(
                state    = dockPager,
                modifier = Modifier.fillMaxWidth()
            ) { page ->
                // Pages further from the centre shrink and fade, so the group in view stands out.
                val isActive = page == activeGroup
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment     = Alignment.CenterVertically,
                    modifier              = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val distance = abs((page - dockPager.currentPage) - dockPager.currentPageOffsetFraction).coerceIn(0f, 1f)
                            val scale = 1f - 0.12f * distance
                            scaleX = scale
                            scaleY = scale
                            alpha  = 1f - 0.65f * distance
                        }
                ) {
                    var vacantOrdinal = 0
                    for (slot in 0 until visibleColumns) {
                        val index = page * DOCK_SLOTS_PER_GROUP + slot
                        val app   = slots.getOrNull(index)
                        if (app != null) {
                            OccupiedDockSlot(
                                app              = app,
                                pm               = pm,
                                dimmed           = pendingAdd != null,
                                hasNotification  = app.packageName in notifiedPackages,
                                showLabels       = showLabels,
                                onLaunch         = if (pendingAdd == null && isActive) { { onLaunch(app.packageName) } } else null,
                                onRemoveFromDock = { onRemoveFromDock(index) }
                            )
                        } else {
                            val suggestion = if (page == 0) group0Suggestions.getOrNull(vacantOrdinal) else null
                            vacantOrdinal++
                            if (pendingAdd != null && isActive) {
                                VacantDockSlot(
                                    highlighted = true,
                                    onTap       = { onSlotTap(slot) }
                                )
                            } else if (suggestion != null) {
                                OccupiedDockSlot(
                                    app              = suggestion,
                                    pm               = pm,
                                    dimmed           = false,
                                    hasNotification  = false,
                                    showLabels       = showLabels,
                                    suggested        = true,
                                    onLaunch         = if (isActive) { { onLaunch(suggestion.packageName) } } else null,
                                    onRemoveFromDock = { onRemoveFromDock(index) },
                                    onPin            = if (isActive) { { onPinSuggestion(suggestion, slot) } } else null
                                )
                            } else {
                                VacantDockSlot(highlighted = false, onTap = null)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OccupiedDockSlot(
    app:              AppInfo,
    pm:               PackageManager,
    dimmed:           Boolean,
    hasNotification:  Boolean,
    showLabels:       Boolean,
    suggested:        Boolean = false, // smart vacant-slot fill (group 0): ✦ badge, long-press pins
    onLaunch:         (() -> Unit)?,
    onRemoveFromDock: () -> Unit,
    onPin:            (() -> Unit)? = null
) {
    var showMenu by remember { mutableStateOf(false) }
    val icon     = rememberAppIcon(app.packageName, pm)
    val slotAlpha = if (dimmed) 0.35f else 1f
    val light     = LocalLightWallpaper.current

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue   = if (isPressed) 0.88f else 1f,
        animationSpec = LauncherAnimations.IconPressSpring,
        label         = "dock_slot_press_scale"
    )

    Box {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            // Press scale / dim alpha are read inside graphicsLayer (handoff §3/§7),
            // never as Modifier.scale/alpha in composition.
            modifier = Modifier
                .graphicsLayer {
                    val s = scale
                    scaleX = s
                    scaleY = s
                    alpha = slotAlpha
                }
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication        = null,
                    onClick           = { onLaunch?.invoke() },
                    onLongClick       = { if (suggested && onPin != null) onPin() else showMenu = true }
                )
                .padding(4.dp)
        ) {
            Box {
                if (icon != null) {
                    Image(
                        bitmap             = icon,
                        contentDescription = app.label,
                        modifier           = Modifier.size(52.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                }
                if (hasNotification) NotificationDot()
                if (suggested) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    ) {
                        Text(
                            "\u2726",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color     = MaterialTheme.colorScheme.onPrimary,
                                fontSize  = 9.sp
                            )
                        )
                    }
                }
            }
            if (showLabels) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text      = app.label,
                    style     = MaterialTheme.typography.labelSmall.copy(
                        color  = if (light) LightWallpaperLabel else Color.White,
                        shadow = if (light) LightWallpaperLabelShadow
                            else Shadow(color = Color.Black.copy(alpha = 0.5f), blurRadius = 4f)
                    ),
                    maxLines  = 1,
                    overflow  = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }

        DropdownMenu(
            expanded          = showMenu,
            onDismissRequest  = { showMenu = false }
        ) {
            DropdownMenuItem(
                text    = { Text("Open") },
                onClick = { showMenu = false; onLaunch?.invoke() }
            )
            DropdownMenuItem(
                text    = { Text("Remove from Dock") },
                onClick = { showMenu = false; onRemoveFromDock() }
            )
        }
    }
}

// ─── Vacant dock slot ─────────────────────────────────────────────────────────

/**
 * The infinite pulse animation is only created when [highlighted] is true
 * (i.e. the user is in dock-placement mode).  When [highlighted] is false the
 * composable renders a static border with no running animation — no frame
 * callbacks, no recompositions, no GPU work — so the home screen is completely
 * idle when the user is just looking at it normally.
 */
@Composable
private fun VacantDockSlot(highlighted: Boolean, onTap: (() -> Unit)?) {
    // Conditionally start the infinite transition only when it is actually
    // needed.  Compose allows conditional composable calls; the slot table
    // entry is recycled when highlighted toggles, which is fine here.
    val borderAlpha: Float
    val borderWidth = if (highlighted) 2.dp else 1.dp
    val primaryColor = MaterialTheme.colorScheme.primary
    val outlineColor = MaterialTheme.colorScheme.outline

    if (highlighted) {
        val infiniteTransition = rememberInfiniteTransition(label = "dock_pulse")
        val pulseAlpha by infiniteTransition.animateFloat(
            initialValue  = 0.4f,
            targetValue   = 1f,
            animationSpec = infiniteRepeatable(
                animation  = tween(durationMillis = 700, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse"
        )
        borderAlpha = pulseAlpha

        Box(
            contentAlignment = Alignment.Center,
            modifier         = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .border(borderWidth, primaryColor.copy(alpha = borderAlpha), CircleShape)
                .then(if (onTap != null) Modifier.clickable { onTap() } else Modifier)
        ) {
            Icon(
                imageVector        = Icons.Default.Add,
                contentDescription = "Place here",
                tint               = primaryColor.copy(alpha = borderAlpha),
                modifier           = Modifier.size(22.dp)
            )
        }
    } else {
        // Static slot — no animation running, no frame callbacks scheduled.
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .border(borderWidth, outlineColor.copy(alpha = 0.3f), CircleShape)
        )
    }
}
