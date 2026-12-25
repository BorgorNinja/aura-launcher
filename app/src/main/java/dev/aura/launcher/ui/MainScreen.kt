package dev.aura.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.launch

/** Pager pages: the widget shelf sits to the left of Home. */
private const val SHELF_PAGE = 0
private const val HOME_PAGE  = 1

/** Vertical travel, in px, that counts as a deliberate swipe down on Home. */
private const val SWIPE_DOWN_PX = 80f

/** Progress past which a released drag settles open. */
private const val OPEN_THRESHOLD = 0.5f

/** How far Home shrinks while the drawer is up (0 = no change). */
private const val HOME_RECEDE = 0.07f

private val DrawerSpring = spring<Float>(dampingRatio = 0.96f, stiffness = 540f)

/**
 * Root of the launcher. The spatial model is two layers:
 *   Layer 0: a two-page pager, widget shelf | Home. Home recedes while the drawer rises.
 *   Layer 1: the app drawer, a sheet that rises from the bottom. Swipe up on Home
 *            drags it with the finger; a release past halfway settles it open.
 * Settings is a full-screen overlay. The bottom navigation bar is gone.
 */
@Composable
fun MainScreen(
    state:       AuraUiState,
    onEvent:     (AuraEvent) -> Unit,
    widgetHost:  SafeAppWidgetHost?,
    onAddWidget: () -> Unit
) {
    val context    = LocalContext.current
    val scope      = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = HOME_PAGE) { 2 }

    val drawerOpen   = state.selectedTab == NavigationTab.APPS
    val settingsOpen = state.selectedTab == NavigationTab.SETTINGS

    // 0 = Home in view, 1 = drawer fully risen. Every layer's motion reads this.
    val drawerProgress = remember { Animatable(0f) }
    var screenHeightPx by remember { mutableFloatStateOf(1f) }

    // Compose the drawer only while it is (or is about to be) on screen.
    val drawerVisible by remember(drawerOpen) {
        derivedStateOf { drawerOpen || drawerProgress.value > 0f }
    }

    // Read by the gesture handler without restarting it on every change.
    val currentDrawerOpen by rememberUpdatedState(drawerOpen)
    val onHomePage by rememberUpdatedState(pagerState.currentPage == HOME_PAGE && !settingsOpen)
    val swipeDownAction by rememberUpdatedState(state.settings.swipeDownAction)
    val currentOnEvent by rememberUpdatedState(onEvent)

    // Opening or closing the drawer by any route (tap, back, dock add) animates it.
    LaunchedEffect(drawerOpen) {
        drawerProgress.animateTo(if (drawerOpen) 1f else 0f, animationSpec = DrawerSpring)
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

    // Back returns to Home. In the drawer, it clears an active search first.
    BackHandler(enabled = state.selectedTab != NavigationTab.HOME) {
        if (state.selectedTab == NavigationTab.APPS && state.searchQuery.isNotBlank()) {
            onEvent(AuraEvent.ClearSearch)
        } else {
            onEvent(AuraEvent.SelectTab(NavigationTab.HOME))
        }
    }

    // One vertical handler for the whole screen: drag the drawer up or down, or
    // trigger the swipe-down action from Home. Horizontal drags stay with the pager.
    val gestures = Modifier.pointerInput(Unit) {
        var total = 0f
        var homeAtStart = false
        var startedOpen = false
        var canDrag = false
        detectVerticalDragGestures(
            onDragStart = {
                total = 0f
                homeAtStart = onHomePage
                startedOpen = currentDrawerOpen
                canDrag = startedOpen || homeAtStart
            },
            onVerticalDrag = { change, amount ->
                total += amount
                if (canDrag) {
                    change.consume()
                    val next = (drawerProgress.value - amount / screenHeightPx).coerceIn(0f, 1f)
                    scope.launch { drawerProgress.snapTo(next) }
                }
            },
            onDragEnd = {
                if (canDrag) {
                    val open = drawerProgress.value > OPEN_THRESHOLD
                    scope.launch { drawerProgress.animateTo(if (open) 1f else 0f, DrawerSpring) }
                    if (open != startedOpen) {
                        currentOnEvent(
                            AuraEvent.SelectTab(if (open) NavigationTab.APPS else NavigationTab.HOME)
                        )
                    }
                } else if (homeAtStart && total > SWIPE_DOWN_PX) {
                    executeGestureAction(context, swipeDownAction)
                }
            },
            onDragCancel = {
                if (canDrag) {
                    val target = if (startedOpen) 1f else 0f
                    scope.launch { drawerProgress.animateTo(target, DrawerSpring) }
                }
            }
        )
    }

    CompositionLocalProvider(LocalWidgetHost provides widgetHost) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { screenHeightPx = it.height.coerceAtLeast(1).toFloat() }
                .then(gestures)
        ) {
            // Layer 0: widget shelf and Home.
            HorizontalPager(
                state    = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = drawerProgress.value
                        val scale = 1f - HOME_RECEDE * p
                        scaleX = scale
                        scaleY = scale
                        alpha = 1f - 0.4f * p
                    }
            ) { page ->
                when (page) {
                    SHELF_PAGE -> WidgetDashboardScreen(state = state, onEvent = onEvent, onAddWidget = onAddWidget)
                    else       -> HomeTab(state = state, onEvent = onEvent)
                }
            }

            // Layer 1: the app drawer rises from the bottom.
            if (drawerVisible) {
                DrawerScreen(
                    state    = state,
                    onEvent  = onEvent,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { translationY = (1f - drawerProgress.value) * screenHeightPx }
                )
            }

            // Settings overlays everything.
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
