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

// ─── State ────────────────────────────────────────────────────────────────────

@Immutable
data class AuraUiState(
    val selectedTab:    NavigationTab    = NavigationTab.HOME,
    val apps:           List<AppInfo>    = emptyList(),
    // 12 slots (3 groups × 4), null = vacant
    val dockSlots:      List<AppInfo?>   = List(12) { null },
    val pendingDockAdd: AppInfo?         = null,
    val searchQuery:    String           = "",
    val searchResults:  List<AppInfo>    = emptyList(),
    // Set when the query is arithmetic, e.g. "18% * 240" -> "43.2".
    val calculatorAnswer: String?        = null,
    val isSearching:    Boolean          = false,
    val settings:       AuraSettings     = AuraSettings(),
    val widgetIds:      List<Int>        = emptyList(),
    // Packages with an active notification; already empty when the
    // notificationDots setting is off, so the UI needs no extra gating.
    val notifiedPackages: Set<String>    = emptySet()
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
    data class SetSwipeDownAction(val action: String)   : AuraEvent
    data class SetDoubleTapAction(val action: String)   : AuraEvent
    data class SetColorTheme(val theme: String)         : AuraEvent
    // Dock management
    data class StartDockAdd(val app: AppInfo)           : AuraEvent
    /** slotIndex 0..3 relative to the active group */
    data class PlaceDockApp(val slotIndex: Int)         : AuraEvent
    /** absIndex 0..11 absolute across all groups */
    data class RemoveFromDock(val absIndex: Int)        : AuraEvent
    /** delta: +1 = advance to next group (swipe left), -1 = go to prev (swipe right) */
    data class RotateDockGroup(val delta: Int)          : AuraEvent
    data object CancelDockAdd                           : AuraEvent
    data object ClearSearch                             : AuraEvent
    data object PickWallpaper                           : AuraEvent
    data object PickWidget                              : AuraEvent
}

// ─── ViewModel ────────────────────────────────────────────────────────────────

@OptIn(FlowPreview::class)
class AuraViewModel(app: Application) : AndroidViewModel(app) {

    private val appRepo      = AppRepository(app)
    private val settingsRepo = SettingsRepository(app)
    private val pm           = app.packageManager

    private val _state       = MutableStateFlow(AuraUiState())
    val state: StateFlow<AuraUiState> = _state

    private val _sideEffects = MutableSharedFlow<SideEffect>(extraBufferCapacity = 1)
    val sideEffects: SharedFlow<SideEffect> = _sideEffects.asSharedFlow()

    init {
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

        // Combine 12 dock slots with app list to produce AppInfo? for each slot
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

        settingsRepo.widgetIds.onEach { ids ->
            _state.update { it.copy(widgetIds = ids) }
        }.launchIn(viewModelScope)

    }

    /**
     * Updates the query and its results together. Ranking runs here, on the main
     * thread, against the in-memory app list. It is fast enough that a debounce
     * would only add lag.
     */
    private fun updateSearch(query: String) {
        _state.update { s ->
            if (query.isBlank()) {
                s.copy(searchQuery = query, isSearching = false,
                       searchResults = emptyList(), calculatorAnswer = null)
            } else {
                s.copy(
                    searchQuery = query,
                    isSearching = true,
                    searchResults = AppSearch.rank(query, s.apps, System.currentTimeMillis()),
                    calculatorAnswer = Calculator.evaluate(query)?.let { Calculator.format(it) }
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
                                calculatorAnswer = null)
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
            is AuraEvent.SetGridColumns     -> viewModelScope.launch { settingsRepo.setGridColumns(event.columns) }
            is AuraEvent.SetDarkTheme       -> viewModelScope.launch { settingsRepo.setDarkThemeMode(event.mode) }
            is AuraEvent.SetNotifDots       -> viewModelScope.launch { settingsRepo.setNotificationDots(event.enabled) }
            is AuraEvent.SetSwipeDownAction -> viewModelScope.launch { settingsRepo.setSwipeDownAction(event.action) }
            is AuraEvent.SetDoubleTapAction -> viewModelScope.launch { settingsRepo.setDoubleTapAction(event.action) }
            is AuraEvent.SetColorTheme      -> viewModelScope.launch { settingsRepo.setColorTheme(event.theme) }
            is AuraEvent.RotateDockGroup    -> {
                val cur      = _state.value.settings.activeDockGroup
                val newGroup = ((cur + event.delta) % 3 + 3) % 3
                // Optimistic update so animation snap is seamless
                _state.update { it.copy(settings = it.settings.copy(activeDockGroup = newGroup)) }
                viewModelScope.launch { settingsRepo.setDockGroup(newGroup) }
            }
            is AuraEvent.StartDockAdd       -> _state.update {
                it.copy(pendingDockAdd = event.app, selectedTab = NavigationTab.HOME)
            }
            is AuraEvent.PlaceDockApp       -> {
                val pending = _state.value.pendingDockAdd ?: return
                val absIdx  = _state.value.settings.activeDockGroup * 4 + event.slotIndex
                _state.update { it.copy(pendingDockAdd = null) }
                viewModelScope.launch { settingsRepo.setDockSlot(absIdx, pending.packageName) }
            }
            is AuraEvent.RemoveFromDock     -> viewModelScope.launch {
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
