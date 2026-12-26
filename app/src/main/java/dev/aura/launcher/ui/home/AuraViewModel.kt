package dev.aura.launcher.ui.home

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.aura.launcher.BuildConfig
import dev.aura.launcher.data.model.AppInfo
import dev.aura.launcher.data.model.AuraSettings
import dev.aura.launcher.data.repository.AppRepository
import dev.aura.launcher.data.repository.SettingsRepository
import dev.aura.launcher.service.NotificationDotService
import dev.aura.launcher.ui.navigation.NavigationTab
import dev.aura.launcher.util.IconCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import dev.aura.launcher.search.AppSearch
import dev.aura.launcher.search.Calculator
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import dev.aura.launcher.data.model.HomeCell
import dev.aura.launcher.search.SettingsShortcut
import dev.aura.launcher.search.SettingsShortcuts
import dev.aura.launcher.data.repository.LauncherShortcut
import dev.aura.launcher.data.repository.ShortcutRepository

// ─── State ────────────────────────────────────────────────────────────────────

@Immutable
data class AuraUiState(
    val selectedTab:    NavigationTab    = NavigationTab.HOME,
    val apps:           List<AppInfo>    = emptyList(),
    val contextualApps:  List<AppInfo>    = emptyList(),
    // 15 canonical slots (3 groups × 5), null = vacant
    val dockSlots:      List<AppInfo?>   = List(15) { null },
    val pendingDockAdd: AppInfo?         = null,
    val searchQuery:    String           = "",
    val searchResults:  List<AppInfo>    = emptyList(),
    // Set when the query is arithmetic, e.g. "18% * 240" -> "43.2".
    val calculatorAnswer: String?        = null,
    // Settings pages that match the query, shown as shortcut rows.
    val shortcutResults: List<SettingsShortcut> = emptyList(),
    // App shortcuts matching the query, from LauncherApps (empty unless this app is the default Home).
    val launcherShortcuts: List<LauncherShortcut> = emptyList(),
    val isSearching:    Boolean          = false,
    val settings:       AuraSettings     = AuraSettings(),
    val widgetIds:      List<Int>        = emptyList(),
    val widgetHeights:  Map<Int, Int>    = emptyMap(),
    // Packages with an active notification; already empty when the
    // notificationDots setting is off, so the UI needs no extra gating.
    val notifiedPackages: Set<String>    = emptySet(),
    // Home workspace: 3–6 configurable columns. null = empty cell.
    val homeCells:       List<HomeCell?> = List(HomeCell.CELLS) { null },
    val pendingHomeAdd:  AppInfo?        = null,
    val movingHomeIndex: Int?            = null
)

// ─── Side effects ─────────────────────────────────────────────────────────────

sealed interface SideEffect {
    data object PickWallpaper : SideEffect
    data object PickWidget    : SideEffect
}

// ─── Events ───────────────────────────────────────────────────────────────────

sealed interface AuraEvent {
    data class SelectTab(val tab: NavigationTab)        : AuraEvent
    data class Search(val query: String)                : AuraEvent
    data class Launch(val packageName: String)          : AuraEvent
    data class Uninstall(val packageName: String)       : AuraEvent
    data class ShowAppInfo(val packageName: String)     : AuraEvent
    data class SetGridColumns(val columns: Int)         : AuraEvent
    data class SetDarkTheme(val mode: String)           : AuraEvent
    data class SetNotifDots(val enabled: Boolean)       : AuraEvent
    data class AddWidget(val id: Int)                   : AuraEvent
    data class RemoveWidget(val id: Int)                : AuraEvent
    data class ReorderWidgets(val ids: List<Int>)         : AuraEvent
    data class SetWidgetHeight(val id: Int, val heightDp: Int) : AuraEvent
    data class SetSwipeDownAction(val action: String)   : AuraEvent
    data class SetDoubleTapAction(val action: String)   : AuraEvent
    data class SetColorTheme(val theme: String)         : AuraEvent
    // Dock management
    data class StartDockAdd(val app: AppInfo)           : AuraEvent
    /** slotIndex 0..4 relative to the active group */
    data class PlaceDockApp(val slotIndex: Int)         : AuraEvent
    /** absIndex 0..14 absolute across all groups */
    data class RemoveFromDock(val absIndex: Int)        : AuraEvent
    /** delta: +1 = advance to next group (swipe left), -1 = go to prev (swipe right) */
    data class RotateDockGroup(val delta: Int)          : AuraEvent
    data object CancelDockAdd                           : AuraEvent
    data object ClearSearch                             : AuraEvent
    data object PickWallpaper                           : AuraEvent
    data object PickWidget                              : AuraEvent
    // Home workspace
    data class StartHomeAdd(val app: AppInfo)                              : AuraEvent
    data class TapHomeCell(val index: Int)                                 : AuraEvent
    data class BeginMoveHome(val index: Int)                               : AuraEvent
    data class RemoveHomeCell(val index: Int)                              : AuraEvent
    data class RemoveFromFolder(val index: Int, val packageName: String)   : AuraEvent
    data object CancelHomeEdit                                             : AuraEvent
    data class LaunchShortcut(val shortcut: LauncherShortcut)              : AuraEvent
    data class SetShowGlance(val value: Boolean)                           : AuraEvent
    data class SetWallpaperScrim(val value: Boolean)                       : AuraEvent
    data class SetSearchShortcuts(val value: Boolean)                      : AuraEvent
    // Home (handoff §6B.1)
    data class SetShowHomeLabels(val value: Boolean)                       : AuraEvent
    data class SetShelfEnabled(val value: Boolean)                         : AuraEvent
    data class SetLockLayout(val value: Boolean)                           : AuraEvent
    data class SetHomeIconSize(val value: Float)                           : AuraEvent
    // At-a-Glance (handoff §6B.2)
    data class SetNextAlarm(val value: Boolean)                            : AuraEvent
    data class SetBatteryEta(val value: Boolean)                           : AuraEvent
    data class SetAudioMedia(val value: Boolean)                           : AuraEvent
    data class SetUse24HourClock(val value: Boolean)                       : AuraEvent
    data class SetUnreadSummary(val value: Boolean)                         : AuraEvent
    // Dock (handoff §6B.3)
    data class SetTriDockEnabled(val value: Boolean)                       : AuraEvent
    data class SetDockColumns(val columns: Int)                            : AuraEvent
    data class SetDockGlassCapsule(val value: Boolean)                     : AuraEvent
    data class SetShowDockLabels(val value: Boolean)                       : AuraEvent
    data class SetSmartVacantFill(val value: Boolean)                      : AuraEvent
    // App Drawer & Search (handoff §6B.4)
    data class SetDrawerColumns(val columns: Int)                          : AuraEvent
    data class SetSuggestedRow(val value: Boolean)                         : AuraEvent
    data class SetDeduplicateDock(val value: Boolean)                      : AuraEvent
    data class SetCategoryChips(val value: Boolean)                        : AuraEvent
    data class SetSearchBarPosition(val position: String)                  : AuraEvent
    data class SetAutoOpenKeyboardOnSwipeUp(val value: Boolean)            : AuraEvent
    data class SetMathAndSettingsSearch(val value: Boolean)                : AuraEvent
    data object ResetFrecencyStats                                         : AuraEvent
}

// ─── ViewModel ────────────────────────────────────────────────────────────────

@OptIn(FlowPreview::class)
class AuraViewModel(app: Application) : AndroidViewModel(app) {

    private val shortcutRepo = ShortcutRepository(app)

    private val appRepo      = AppRepository(app)
    private val settingsRepo = SettingsRepository(app)
    private val pm           = app.packageManager

    private val _state       = MutableStateFlow(AuraUiState())
    val state: StateFlow<AuraUiState> = _state

    private val _sideEffects = MutableSharedFlow<SideEffect>(extraBufferCapacity = 1)
    val sideEffects: SharedFlow<SideEffect> = _sideEffects.asSharedFlow()

    init {
        appRepo.contextualApps.onEach { list ->
            _state.update { it.copy(contextualApps = list) }
        }.launchIn(viewModelScope)

        appRepo.allApps.onEach { list ->
            _state.update { s ->
                val next = s.copy(apps = list)
                if (next.isSearching) {
                    next.copy(searchResults = AppSearch.rank(next.searchQuery, list, System.currentTimeMillis()))
                } else {
                    next
                }
            }
            viewModelScope.launch(Dispatchers.IO) {
                IconCache.preload(list.map { it.packageName }, pm)
            }
        }.launchIn(viewModelScope)

        // Combine the 15 canonical dock slots with the app list to produce AppInfo? for each slot
        combine(appRepo.allApps, settingsRepo.dockSlots) { apps, pkgSlots ->
            val map = apps.associateBy { it.packageName }
            pkgSlots.map { pkg -> if (pkg == null) null else map[pkg] }
        }.onEach { slots ->
            _state.update { it.copy(dockSlots = slots) }
        }.launchIn(viewModelScope)

        settingsRepo.settings.onEach { s ->
            _state.update { it.copy(settings = s) }
        }.launchIn(viewModelScope)

        if (BuildConfig.SPECIAL_ACCESS_FEATURES) {
            combine(NotificationDotService.activePackages, settingsRepo.settings) { active, s ->
                if (s.notificationDots) active else emptySet()
            }.onEach { pkgs ->
                _state.update { it.copy(notifiedPackages = pkgs) }
            }.launchIn(viewModelScope)
        } else {
            _state.update { it.copy(notifiedPackages = emptySet()) }
        }

        settingsRepo.homeCells.onEach { cells ->
            _state.update { it.copy(homeCells = cells) }
        }.launchIn(viewModelScope)

        settingsRepo.widgetIds.onEach { ids ->
            _state.update { it.copy(widgetIds = ids) }
        }.launchIn(viewModelScope)

        settingsRepo.widgetHeights.onEach { heights ->
            _state.update { it.copy(widgetHeights = heights) }
        }.launchIn(viewModelScope)

    }

    /** Places [pkg] into cell [index]. Returns false when the cell cannot take it: a full folder, or the same app. */
    private fun placeHomeApp(index: Int, pkg: String): Boolean {
        val target = _state.value.homeCells.getOrNull(index)
        val result: HomeCell = when {
            target == null                -> HomeCell(listOf(pkg))
            target.packages.contains(pkg) -> return false
            target.isFolder               -> if (target.packages.size < HomeCell.FOLDER_MAX) {
                HomeCell(target.packages + pkg)
            } else {
                return false
            }
            else                          -> HomeCell(listOf(target.packages.first(), pkg)) // two apps make a folder
        }
        commitHome { it[index] = result }
        return true
    }

    /** Tapping a cell places the pending app there, or completes a move or swap. */
    private fun handleHomeTap(index: Int) {
        val s = _state.value
        if (s.settings.lockLayout) return
        s.pendingHomeAdd?.let { app ->
            if (placeHomeApp(index, app.packageName)) _state.update { it.copy(pendingHomeAdd = null) }
            return
        }
        val from = s.movingHomeIndex ?: return
        _state.update { it.copy(movingHomeIndex = null) }
        if (from != index) {
            commitHome { cells ->
                val moved = cells[from]
                cells[from] = cells[index]
                cells[index] = moved
            }
        }
    }

    /** Applies [edit] to a copy of the grid, updates state at once, and persists it. */
    private fun commitHome(edit: (MutableList<HomeCell?>) -> Unit) {
        val updated = _state.value.homeCells.toMutableList().also(edit)
        _state.update { it.copy(homeCells = updated) }
        viewModelScope.launch { settingsRepo.setHomeCells(updated) }
    }

    /** Refreshes app shortcut results for [query]. Results that arrive after the query has changed are dropped. */
    private fun refreshLauncherShortcuts(query: String) {
        if (query.isBlank() || !_state.value.settings.searchShortcuts) {
            _state.update { it.copy(launcherShortcuts = emptyList()) }
            return
        }
        viewModelScope.launch {
            val found = shortcutRepo.search(query)
            _state.update { st -> if (st.searchQuery == query) st.copy(launcherShortcuts = found) else st }
        }
    }

    /**
     * Updates the query and its results together. Ranking runs here, on the main
     * thread, against the in-memory app list. It is fast enough that a debounce
     * would only add lag.
     */
    private fun updateSearch(query: String) {
        refreshLauncherShortcuts(query)
        _state.update { s ->
            if (query.isBlank()) {
                s.copy(searchQuery = query, isSearching = false,
                       searchResults = emptyList(), calculatorAnswer = null, shortcutResults = emptyList())
            } else {
                s.copy(
                    searchQuery = query,
                    isSearching = true,
                    searchResults = AppSearch.rank(query, s.apps, System.currentTimeMillis()),
                    calculatorAnswer = Calculator.evaluate(query)?.let { Calculator.format(it) },
                    shortcutResults = if (s.settings.searchShortcuts) SettingsShortcuts.match(query) else emptyList()
                )
            }
        }
    }

    fun onEvent(event: AuraEvent) {
        when (event) {
            is AuraEvent.SelectTab          -> {
                if (event.tab == NavigationTab.HOME) {
                    _state.update {
                        it.copy(selectedTab = event.tab, searchQuery = "",
                                isSearching = false, searchResults = emptyList(),
                                calculatorAnswer = null,
                                shortcutResults = emptyList())
                    }
                } else {
                    _state.update { it.copy(selectedTab = event.tab) }
                }
            }
            is AuraEvent.Search             -> updateSearch(event.query)
            AuraEvent.ClearSearch           -> updateSearch("")
            is AuraEvent.Launch             -> viewModelScope.launch { appRepo.launch(getApplication(), event.packageName) }
            is AuraEvent.Uninstall          -> viewModelScope.launch { appRepo.uninstall(getApplication(), event.packageName) }
            is AuraEvent.ShowAppInfo        -> viewModelScope.launch { appRepo.openAppInfo(getApplication(), event.packageName) }
            AuraEvent.PickWallpaper         -> viewModelScope.launch { _sideEffects.emit(SideEffect.PickWallpaper) }
            AuraEvent.PickWidget            -> viewModelScope.launch { _sideEffects.emit(SideEffect.PickWidget) }
            is AuraEvent.AddWidget          -> viewModelScope.launch { settingsRepo.addWidgetId(event.id) }
            is AuraEvent.RemoveWidget       -> viewModelScope.launch { settingsRepo.removeWidgetId(event.id) }
            is AuraEvent.ReorderWidgets     -> viewModelScope.launch { settingsRepo.setWidgetOrder(event.ids) }
            is AuraEvent.SetWidgetHeight    -> viewModelScope.launch { settingsRepo.setWidgetHeight(event.id, event.heightDp) }
            is AuraEvent.SetGridColumns     -> viewModelScope.launch { settingsRepo.setGridColumns(event.columns) }
            is AuraEvent.SetDarkTheme       -> viewModelScope.launch { settingsRepo.setDarkThemeMode(event.mode) }
            is AuraEvent.SetNotifDots       -> viewModelScope.launch { settingsRepo.setNotificationDots(event.enabled) }
            is AuraEvent.SetSwipeDownAction -> viewModelScope.launch { settingsRepo.setSwipeDownAction(event.action) }
            is AuraEvent.SetDoubleTapAction -> viewModelScope.launch { settingsRepo.setDoubleTapAction(event.action) }
            is AuraEvent.SetColorTheme      -> viewModelScope.launch { settingsRepo.setColorTheme(event.theme) }
            is AuraEvent.LaunchShortcut     -> shortcutRepo.start(event.shortcut)
            is AuraEvent.SetShowGlance      -> viewModelScope.launch { settingsRepo.setShowGlance(event.value) }
            is AuraEvent.SetWallpaperScrim  -> viewModelScope.launch { settingsRepo.setWallpaperScrim(event.value) }
            is AuraEvent.SetSearchShortcuts -> viewModelScope.launch { settingsRepo.setSearchShortcuts(event.value) }
            // Home (handoff §6B.1)
            is AuraEvent.SetShowHomeLabels -> viewModelScope.launch { settingsRepo.setShowHomeLabels(event.value) }
            is AuraEvent.SetShelfEnabled   -> viewModelScope.launch { settingsRepo.setShelfEnabled(event.value) }
            is AuraEvent.SetLockLayout     -> {
                if (event.value) _state.update { it.copy(pendingHomeAdd = null, movingHomeIndex = null, pendingDockAdd = null) }
                viewModelScope.launch { settingsRepo.setLockLayout(event.value) }
            }
            is AuraEvent.SetHomeIconSize   -> viewModelScope.launch { settingsRepo.setHomeIconSize(event.value) }
            // At-a-Glance (handoff §6B.2)
            is AuraEvent.SetNextAlarm      -> viewModelScope.launch { settingsRepo.setNextAlarm(event.value) }
            is AuraEvent.SetBatteryEta     -> viewModelScope.launch { settingsRepo.setBatteryEta(event.value) }
            is AuraEvent.SetAudioMedia     -> viewModelScope.launch { settingsRepo.setAudioMedia(event.value) }
            is AuraEvent.SetUse24HourClock -> viewModelScope.launch { settingsRepo.setUse24HourClock(event.value) }
            is AuraEvent.SetUnreadSummary   -> viewModelScope.launch { settingsRepo.setUnreadSummary(event.value) }
            // Dock (handoff §6B.3)
            is AuraEvent.SetTriDockEnabled  -> viewModelScope.launch { settingsRepo.setTriDockEnabled(event.value) }
            is AuraEvent.SetDockColumns     -> viewModelScope.launch { settingsRepo.setDockColumns(event.columns) }
            is AuraEvent.SetDockGlassCapsule -> viewModelScope.launch { settingsRepo.setDockGlassCapsule(event.value) }
            is AuraEvent.SetShowDockLabels  -> viewModelScope.launch { settingsRepo.setShowDockLabels(event.value) }
            is AuraEvent.SetSmartVacantFill -> viewModelScope.launch { settingsRepo.setSmartVacantFill(event.value) }
            // App Drawer & Search (handoff §6B.4)
            is AuraEvent.SetDrawerColumns  -> viewModelScope.launch { settingsRepo.setDrawerColumns(event.columns) }
            is AuraEvent.SetSuggestedRow   -> viewModelScope.launch { settingsRepo.setSuggestedRow(event.value) }
            is AuraEvent.SetDeduplicateDock -> viewModelScope.launch { settingsRepo.setDeduplicateDock(event.value) }
            is AuraEvent.SetCategoryChips  -> viewModelScope.launch { settingsRepo.setCategoryChips(event.value) }
            is AuraEvent.SetSearchBarPosition -> viewModelScope.launch { settingsRepo.setSearchBarPosition(event.position) }
            is AuraEvent.SetAutoOpenKeyboardOnSwipeUp -> viewModelScope.launch { settingsRepo.setAutoOpenKeyboardOnSwipeUp(event.value) }
            is AuraEvent.SetMathAndSettingsSearch -> viewModelScope.launch { settingsRepo.setMathAndSettingsSearch(event.value) }
            AuraEvent.ResetFrecencyStats ->
                viewModelScope.launch { appRepo.resetFrecencyStats() }
            is AuraEvent.StartHomeAdd       -> if (!_state.value.settings.lockLayout) _state.update {
                it.copy(pendingHomeAdd = event.app, movingHomeIndex = null, selectedTab = NavigationTab.HOME)
            }
            is AuraEvent.BeginMoveHome      -> if (!_state.value.settings.lockLayout) _state.update {
                it.copy(movingHomeIndex = event.index, pendingHomeAdd = null)
            }
            is AuraEvent.TapHomeCell        -> handleHomeTap(event.index)
            is AuraEvent.RemoveHomeCell     -> if (!_state.value.settings.lockLayout) {
                commitHome { it[event.index] = null }
                _state.update { st -> st.copy(movingHomeIndex = null) }
            }
            is AuraEvent.RemoveFromFolder   -> if (!_state.value.settings.lockLayout) commitHome { cells ->
                val cell = cells.getOrNull(event.index) ?: return@commitHome
                val rest = cell.packages.filterNot { it == event.packageName }
                cells[event.index] = if (rest.isEmpty()) null else HomeCell(rest)
            }
            AuraEvent.CancelHomeEdit        -> _state.update {
                it.copy(pendingHomeAdd = null, movingHomeIndex = null)
            }
            is AuraEvent.RotateDockGroup    -> {
                if (!_state.value.settings.triDockEnabled) return
                val cur      = _state.value.settings.activeDockGroup
                val newGroup = ((cur + event.delta) % 3 + 3) % 3
                // Optimistic update so animation snap is seamless
                _state.update { it.copy(settings = it.settings.copy(activeDockGroup = newGroup)) }
                viewModelScope.launch { settingsRepo.setDockGroup(newGroup) }
            }
            is AuraEvent.StartDockAdd       -> if (!_state.value.settings.lockLayout) _state.update {
                it.copy(pendingDockAdd = event.app, selectedTab = NavigationTab.HOME)
            }
            is AuraEvent.PlaceDockApp       -> {
                if (_state.value.settings.lockLayout) return
                val pending = _state.value.pendingDockAdd ?: return
                val settings = _state.value.settings
                if (event.slotIndex !in 0 until settings.dockColumns.coerceIn(4, 5)) return
                val group = if (settings.triDockEnabled) settings.activeDockGroup else 0
                val absIdx  = group * 5 + event.slotIndex
                _state.update { it.copy(pendingDockAdd = null) }
                viewModelScope.launch { settingsRepo.setDockSlot(absIdx, pending.packageName) }
            }
            is AuraEvent.RemoveFromDock     -> if (!_state.value.settings.lockLayout) viewModelScope.launch {
                settingsRepo.setDockSlot(event.absIndex, null)
            }
            AuraEvent.CancelDockAdd         -> _state.update { it.copy(pendingDockAdd = null) }
        }
    }

    class Factory(private val app: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
            AuraViewModel(app) as T
    }
}
