package dev.aura.launcher.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.aura.launcher.ui.animation.LocalAuraAnimatedVisibilityScope
import dev.aura.launcher.ui.animation.LocalAuraSharedTransitionScope
import dev.aura.launcher.ui.drawer.DrawerScreen
import dev.aura.launcher.ui.home.AuraEvent
import dev.aura.launcher.ui.home.AuraUiState
import dev.aura.launcher.ui.home.HomeTab
import dev.aura.launcher.ui.home.executeGestureAction
import dev.aura.launcher.ui.navigation.NavigationTab
import dev.aura.launcher.ui.settings.SettingsScreen
import dev.aura.launcher.ui.widgets.WidgetDashboardScreen
import dev.aura.launcher.widget.LocalWidgetHost
import dev.aura.launcher.widget.SafeAppWidgetHost
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import dev.aura.launcher.util.rememberLightWallpaper
import dev.aura.launcher.util.LocalLightWallpaper
import dev.aura.launcher.util.WallpaperScrim

/** Pager pages: the widget shelf sits to the left of Home. */
private const val SHELF_PAGE = 0
private const val HOME_PAGE  = 1

/** How far Home shrinks while the drawer is up (0 = no change). */
private const val HOME_RECEDE = 0.07f

/** Distance below Home at which a pull becomes the swipe-down (notification) action. */
private val SHADE_DISTANCE = 120.dp

/** Rest positions of the drawer sheet, from top to bottom. */
enum class SheetValue { Drawer, Home, Shade }

private val SheetSpring = spring<Float>(dampingRatio = 0.96f, stiffness = 540f)

/**
 * Animates the sheet to [restOffset], then settles on [rest] so that currentValue
 * changes and the settle listeners fire. Compose 1.7 has no animateTo on
 * AnchoredDraggableState, so the motion is driven through anchoredDrag.
 */
private suspend fun AnchoredDraggableState<SheetValue>.animateSheetTo(rest: SheetValue, restOffset: Float) {
    val start = offset
    if (start.isNaN()) return  // anchors are not measured yet; the first layout will settle them
    val animatable = Animatable(start)
    coroutineScope {
        // Forward each animated frame into the anchored drag. The animation's own block is
        // not a suspend context, so the drag runs in a sibling coroutine.
        val follower = launch {
            snapshotFlow { animatable.value }.collect { frame ->
                anchoredDrag { dragTo(frame) }
            }
        }
        animatable.animateTo(targetValue = restOffset, animationSpec = SheetSpring)
        follower.cancel()
    }
    // The offset now sits on the rest anchor, so settle commits to it and updates currentValue.
    settle(0f)
}

/**
 * Root of the launcher. Two layers:
 *   Layer 0: a two-page pager, widget shelf | Home. Home recedes while the drawer rises.
 *   Layer 1: the app drawer, a sheet on an AnchoredDraggableState. Drag up from Home to
 *            open it; release past halfway to settle open. Drag down on it to close.
 * Pulling down from Home settles on the Shade anchor, which runs the swipe-down action
 * and springs back. Settings is a full-screen overlay.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MainScreen(
    state:       AuraUiState,
    onEvent:     (AuraEvent) -> Unit,
    widgetHost:  SafeAppWidgetHost?,
    onAddWidget: () -> Unit
) {
    val context    = LocalContext.current
    val density    = LocalDensity.current
    val pagerState = rememberPagerState(initialPage = HOME_PAGE) { 2 }

    val drawerOpen   = state.selectedTab == NavigationTab.APPS
    val settingsOpen = state.selectedTab == NavigationTab.SETTINGS

    var screenHeightPx by remember { mutableFloatStateOf(1f) }
    val shadeDistancePx = with(density) { SHADE_DISTANCE.toPx() }

    // Only Home at rest may reach Shade. Without this check, closing the drawer by
    // dragging far down would also fire the notification action.
    val homeAtRest = remember { mutableStateOf(true) }
    val sheet = remember(density) {
        AnchoredDraggableState(
            initialValue        = SheetValue.Home,
            positionalThreshold = { distance: Float -> distance * 0.5f },
            velocityThreshold   = { with(density) { 125.dp.toPx() } },
            snapAnimationSpec   = spring<Float>(dampingRatio = 0.96f, stiffness = 540f),
            decayAnimationSpec  = exponentialDecay<Float>(),
            confirmValueChange  = { target -> target != SheetValue.Shade || homeAtRest.value }
        )
    }

    // Pixel offset of each rest position: Drawer at the top, Home at the bottom of the screen.
    fun offsetOf(rest: SheetValue): Float = when (rest) {
        SheetValue.Drawer -> 0f
        SheetValue.Home   -> screenHeightPx
        SheetValue.Shade  -> screenHeightPx + shadeDistancePx
    }

    val lightWallpaper = rememberLightWallpaper()
    val currentTab      by rememberUpdatedState(state.selectedTab)
    val currentQuery    by rememberUpdatedState(state.searchQuery)
    val swipeDownAction by rememberUpdatedState(state.settings.swipeDownAction)
    val shelfEnabledNow by rememberUpdatedState(state.settings.shelfEnabled)

    // Where back from Settings should land: the page Settings was opened from
    // (Home, the -1 shelf, or the drawer), not always Home. Settings only
    // overwrites selectedTab, so the origin is remembered here last time a
    // non-SETTINGS tab was showing.
    var tabBeforeSettings by remember { mutableStateOf(NavigationTab.HOME) }
    LaunchedEffect(state.selectedTab) {
        if (state.selectedTab != NavigationTab.SETTINGS) {
            tabBeforeSettings = state.selectedTab
        }
    }

    // Pill taps select APPS while the sheet is still at Home; a swipe-up settle
    // selects APPS only once the sheet is already at Drawer. Remembering that
    // distinction lets the drawer auto-focus for pill taps, while swipe-up
    // focus stays gated by autoOpenKeyboardOnSwipeUp.
    var pillOpened by remember { mutableStateOf(false) }
    LaunchedEffect(state.selectedTab) {
        if (state.selectedTab == NavigationTab.APPS && sheet.currentValue == SheetValue.Home) {
            pillOpened = true
        }
        if (state.selectedTab != NavigationTab.APPS) pillOpened = false
    }

    // Fractional drawer position: 1 = drawer fully up, 0 = Home. Guards against the
    // offset not being measured yet (NaN) on the first frame.
    fun drawerProgress(): Float {
        val offset = sheet.offset
        return if (offset.isNaN() || screenHeightPx <= 1f) 0f
        else (1f - offset / screenHeightPx).coerceIn(0f, 1f)
    }

    val drawerVisible by remember(drawerOpen) {
        derivedStateOf { drawerOpen || (!sheet.offset.isNaN() && sheet.offset < screenHeightPx - 1f) }
    }

    LaunchedEffect(sheet) {
        snapshotFlow { sheet.currentValue == SheetValue.Home }.collect { homeAtRest.value = it }
    }

    // A settled position becomes a tab change, and Shade runs the swipe-down action.
    LaunchedEffect(sheet) {
        snapshotFlow { sheet.currentValue }.collect { value ->
            when (value) {
                SheetValue.Drawer -> if (currentTab != NavigationTab.APPS) {
                    onEvent(AuraEvent.SelectTab(NavigationTab.APPS))
                }
                SheetValue.Home -> if (currentTab == NavigationTab.APPS) {
                    onEvent(AuraEvent.SelectTab(NavigationTab.HOME))
                }
                SheetValue.Shade -> {
                    executeGestureAction(context, swipeDownAction)
                    sheet.animateSheetTo(SheetValue.Home, offsetOf(SheetValue.Home))
                }
            }
        }
    }

    // Any route (tab tap, back, dock add) that changes the tab animates the sheet to match.
    LaunchedEffect(state.selectedTab) {
        when (state.selectedTab) {
            NavigationTab.APPS -> if (sheet.currentValue != SheetValue.Drawer) {
                sheet.animateSheetTo(SheetValue.Drawer, offsetOf(SheetValue.Drawer))
            }
            NavigationTab.HOME -> if (sheet.currentValue == SheetValue.Drawer) {
                sheet.animateSheetTo(SheetValue.Home, offsetOf(SheetValue.Home))
            }
            else -> Unit
        }
    }

    // Keep the pager in step with tab changes that come from elsewhere.
    // A disabled shelf (AuraSettings.shelfEnabled) is unreachable, so a
    // WIDGETS route falls back to Home instead of the shelf page.
    LaunchedEffect(state.selectedTab) {
        val target = when (state.selectedTab) {
            NavigationTab.WIDGETS -> if (state.settings.shelfEnabled) SHELF_PAGE else HOME_PAGE
            NavigationTab.HOME    -> HOME_PAGE
            else                  -> null
        }
        if (target != null && pagerState.currentPage != target) {
            pagerState.animateScrollToPage(target)
        }
    }

    // Turning the shelf off while it is showing returns to Home. The pager
    // keeps a static 2-page count (page indices never shift under
    // rememberPagerState); the shelf page is emptied and locked below.
    LaunchedEffect(state.settings.shelfEnabled) {
        if (!state.settings.shelfEnabled && currentTab == NavigationTab.WIDGETS) {
            onEvent(AuraEvent.SelectTab(NavigationTab.HOME))
        }
        if (!state.settings.shelfEnabled && pagerState.currentPage == SHELF_PAGE) {
            pagerState.animateScrollToPage(HOME_PAGE)
            if (currentTab == NavigationTab.WIDGETS) {
                onEvent(AuraEvent.SelectTab(NavigationTab.HOME))
            }
        }
    }

    // A settled page swipe is reported back as a tab change. The shelf page
    // only counts as WIDGETS while the shelf is enabled (see above).
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (currentTab != NavigationTab.SETTINGS && currentTab != NavigationTab.APPS) {
                onEvent(AuraEvent.SelectTab(
                    if (page == SHELF_PAGE && shelfEnabledNow) NavigationTab.WIDGETS else NavigationTab.HOME
                ))
            }
        }
    }

    // Predictive back: while the gesture is in progress, the drawer follows it down.
    // Committing closes the drawer (or clears its search first). Cancelling springs it back.
    PredictiveBackHandler(enabled = state.selectedTab != NavigationTab.HOME) { progress ->
        try {
            progress.collect { event ->
                if (currentTab == NavigationTab.APPS && currentQuery.isBlank()) {
                    sheet.anchoredDrag { dragTo(screenHeightPx * event.progress) }
                }
            }
            if (currentTab == NavigationTab.APPS && currentQuery.isNotBlank()) {
                sheet.animateSheetTo(SheetValue.Drawer, offsetOf(SheetValue.Drawer))
                onEvent(AuraEvent.ClearSearch)
            } else if (currentTab == NavigationTab.SETTINGS) {
                // Unwind one level: back to wherever Settings was opened from.
                // The sheet/pager effects above animate that page back in.
                onEvent(AuraEvent.SelectTab(tabBeforeSettings))
            } else {
                onEvent(AuraEvent.SelectTab(NavigationTab.HOME))
            }
        } catch (e: CancellationException) {
            if (currentTab == NavigationTab.APPS) sheet.animateSheetTo(SheetValue.Drawer, offsetOf(SheetValue.Drawer))
        }
    }

    SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalWidgetHost provides widgetHost,
            LocalLightWallpaper provides lightWallpaper,
            LocalAuraSharedTransitionScope provides this
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { size ->
                    screenHeightPx = size.height.coerceAtLeast(1).toFloat()
                    sheet.updateAnchors(
                        DraggableAnchors {
                            SheetValue.Drawer at 0f
                            SheetValue.Home at screenHeightPx
                            SheetValue.Shade at screenHeightPx + shadeDistancePx
                        }
                    )
                }
                .anchoredDraggable(
                    state       = sheet,
                    orientation = Orientation.Vertical,
                    enabled     = !settingsOpen
                )
        ) {
            if (state.settings.wallpaperScrim) {
                WallpaperScrim(light = lightWallpaper, modifier = Modifier.fillMaxSize())
            }

            // Layer 0: widget shelf and Home. Home recedes as the drawer rises.
            HorizontalPager(
                state             = pagerState,
                userScrollEnabled = state.settings.shelfEnabled,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = drawerProgress()
                        val scale = 1f - HOME_RECEDE * p
                        scaleX = scale
                        scaleY = scale
                        alpha  = 1f - 0.4f * p
                    }
            ) { page ->
                when (page) {
                    // Empty page while disabled: no widget host views are
                    // created off-screen for a shelf the user turned off.
                    SHELF_PAGE -> if (state.settings.shelfEnabled) {
                        WidgetDashboardScreen(state = state, onEvent = onEvent, onAddWidget = onAddWidget)
                    } else {
                        Box(Modifier.fillMaxSize())
                    }
                    else       -> HomeTab(state = state, onEvent = onEvent, searchPillVisible = !drawerVisible)
                }
            }

            // Layer 1: the app drawer. Its offset is the sheet's anchored position.
            // AnimatedVisibility keeps its search field in the shared-transition tree
            // for the exit frame, so the Home pill can receive the returning bounds.
            AnimatedVisibility(
                visible = drawerVisible,
                modifier = Modifier.fillMaxSize(),
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                CompositionLocalProvider(LocalAuraAnimatedVisibilityScope provides this) {
                    DrawerScreen(
                        state    = state,
                        onEvent  = onEvent,
                        autoFocusSearch = sheet.targetValue == SheetValue.Drawer &&
                            (pillOpened || state.settings.autoOpenKeyboardOnSwipeUp),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val offset = sheet.offset
                                translationY = if (offset.isNaN()) screenHeightPx else offset
                            }
                    )
                }
            }

            AnimatedVisibility(
                visible  = settingsOpen,
                modifier = Modifier.fillMaxSize(),
                enter    = fadeIn(),
                exit     = fadeOut()
            ) {
                SettingsScreen(state = state, onEvent = onEvent)
            }
        }
        }
    }
}
