package dev.aura.launcher.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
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
import kotlin.coroutines.cancellation.CancellationException

/** Pager pages: the widget shelf sits to the left of Home. */
private const val SHELF_PAGE = 0
private const val HOME_PAGE  = 1

/** How far Home shrinks while the drawer is up (0 = no change). */
private const val HOME_RECEDE = 0.07f

/** Distance below Home at which a pull becomes the swipe-down (notification) action. */
private val SHADE_DISTANCE = 120.dp

/** Rest positions of the drawer sheet, from top to bottom. */
enum class SheetValue { Drawer, Home, Shade }

/**
 * Root of the launcher. Two layers:
 *   Layer 0: a two-page pager, widget shelf | Home. Home recedes while the drawer rises.
 *   Layer 1: the app drawer, a sheet on an AnchoredDraggableState. Drag up from Home to
 *            open it; release past halfway to settle open. Drag down on it to close.
 * Pulling down from Home settles on the Shade anchor, which runs the swipe-down action
 * and springs back. Settings is a full-screen overlay.
 */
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

    val currentTab      by rememberUpdatedState(state.selectedTab)
    val currentQuery    by rememberUpdatedState(state.searchQuery)
    val swipeDownAction by rememberUpdatedState(state.settings.swipeDownAction)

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
                    sheet.animateTo(SheetValue.Home)
                }
            }
        }
    }

    // Any route (tab tap, back, dock add) that changes the tab animates the sheet to match.
    LaunchedEffect(state.selectedTab) {
        when (state.selectedTab) {
            NavigationTab.APPS -> if (sheet.currentValue != SheetValue.Drawer) {
                sheet.animateTo(SheetValue.Drawer)
            }
            NavigationTab.HOME -> if (sheet.currentValue == SheetValue.Drawer) {
                sheet.animateTo(SheetValue.Home)
            }
            else -> Unit
        }
    }

    // Keep the pager in step with tab changes that come from elsewhere.
    LaunchedEffect(state.selectedTab) {
        val target = when (state.selectedTab) {
            NavigationTab.WIDGETS -> SHELF_PAGE
            NavigationTab.HOME    -> HOME_PAGE
            else                  -> null
        }
        if (target != null && pagerState.currentPage != target) {
            pagerState.animateScrollToPage(target)
        }
    }

    // A settled page swipe is reported back as a tab change.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            onEvent(AuraEvent.SelectTab(if (page == SHELF_PAGE) NavigationTab.WIDGETS else NavigationTab.HOME))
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
                sheet.animateTo(SheetValue.Drawer)
                onEvent(AuraEvent.ClearSearch)
            } else {
                onEvent(AuraEvent.SelectTab(NavigationTab.HOME))
            }
        } catch (e: CancellationException) {
            if (currentTab == NavigationTab.APPS) sheet.animateTo(SheetValue.Drawer)
        }
    }

    CompositionLocalProvider(LocalWidgetHost provides widgetHost) {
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
            // Layer 0: widget shelf and Home. Home recedes as the drawer rises.
            HorizontalPager(
                state    = pagerState,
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
                    SHELF_PAGE -> WidgetDashboardScreen(state = state, onEvent = onEvent, onAddWidget = onAddWidget)
                    else       -> HomeTab(state = state, onEvent = onEvent)
                }
            }

            // Layer 1: the app drawer. Its offset is the sheet's anchored position.
            if (drawerVisible) {
                DrawerScreen(
                    state    = state,
                    onEvent  = onEvent,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val offset = sheet.offset
                            translationY = if (offset.isNaN()) screenHeightPx else offset
                        }
                )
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
