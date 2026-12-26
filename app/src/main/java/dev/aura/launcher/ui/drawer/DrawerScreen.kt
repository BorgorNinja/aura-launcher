package dev.aura.launcher.ui.drawer

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import dev.aura.launcher.ui.animation.LauncherAnimations
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.pm.ApplicationInfo
import dev.aura.launcher.data.model.AppInfo
import dev.aura.launcher.search.AppSearch
import dev.aura.launcher.search.Calculator
import dev.aura.launcher.ui.animation.auraSearchSharedBounds
import dev.aura.launcher.ui.home.AuraEvent
import dev.aura.launcher.ui.home.AuraUiState
import dev.aura.launcher.ui.util.NotificationDot
import dev.aura.launcher.ui.util.rememberAppIcon
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.material.icons.filled.Home
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Settings
import android.content.Context
import android.content.Intent
import dev.aura.launcher.search.SettingsShortcut
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Star
import dev.aura.launcher.data.repository.LauncherShortcut

/**
 * Drawer with a bottom-anchored search pill (shared position with Home; `top`
 * when the searchBarPosition setting asks for it), a deduplicated Suggested
 * row, and an A–Z index with a floating preview bubble.
 *
 * Settings wiring (AuraSettings): drawerColumns for the grid, suggestedRow +
 * deduplicateDock for the Suggested row, categoryChips for the optional
 * category filter chips, mathAndSettingsSearch for the util/shortcut rows.
 * [categoryChipsEnabled] is an explicit override OR-ed with the setting.
 */
@Composable
fun DrawerScreen(
    state:   AuraUiState,
    onEvent: (AuraEvent) -> Unit,
    modifier: Modifier = Modifier,
    categoryChipsEnabled: Boolean = false,
    autoFocusSearch: Boolean = false
) {
    val context     = LocalContext.current
    val pm          = context.packageManager
    val columns     = state.settings.drawerColumns.coerceIn(1, 6)
    val haptic      = LocalHapticFeedback.current
    val clipboard   = LocalClipboardManager.current

    // Optional category filter chips, gated by the categoryChips setting
    // (or the explicit parameter override).
    val categoryChipsOn = categoryChipsEnabled || state.settings.categoryChips
    var selectedCategory by remember { mutableStateOf<Int?>(null) }
    val availableCategories = remember(state.apps, categoryChipsOn) {
        if (!categoryChipsOn) emptyList()
        else state.apps.map { it.category }
            .filter { it != ApplicationInfo.CATEGORY_UNDEFINED }
            .distinct().sorted()
    }
    val effectiveCategory = selectedCategory?.takeIf { it in availableCategories }

    val displayList = when {
        state.isSearching -> state.searchResults
        effectiveCategory != null -> state.apps.filter { it.category == effectiveCategory }
        else -> state.apps
    }

    // Deduplicated Suggested row: top frecency, excluding the active dock group
    // Canonical dock is 3 groups × 5 slots; the visible column count is configurable.
    val dockColumns = state.settings.dockColumns.coerceIn(4, 5)
    val activeDockGroup = if (state.settings.triDockEnabled) state.settings.activeDockGroup.coerceIn(0, 2) else 0
    val activeDockSlots = remember(state.dockSlots, activeDockGroup, dockColumns) {
        state.dockSlots.drop(activeDockGroup * 5).take(dockColumns)
    }
    val activeDockPackages = remember(activeDockSlots) {
        activeDockSlots.mapNotNull { it?.packageName }.toSet()
    }
    val suggestedExclude =
        if (state.settings.deduplicateDock) activeDockPackages else emptySet()
    val suggested = remember(state.apps, state.contextualApps, suggestedExclude) {
        val contextual = state.contextualApps.filterNot { it.packageName in suggestedExclude }
        val frecency = AppSearch.suggested(
            state.apps, suggestedExclude, System.currentTimeMillis(), limit = 5
        )
        (contextual + frecency).distinctBy { it.packageName }.take(5)
    }
    val suggestedVisible = state.settings.suggestedRow && !state.isSearching &&
        effectiveCategory == null && suggested.isNotEmpty()

    // Offline unit conversion ("10 km to mi") when the query is not arithmetic.
    // Calculator.convert is pure Kotlin; computed here so no ViewModel change is needed.
    val conversionAnswer = remember(state.searchQuery, state.isSearching) {
        if (state.isSearching && state.calculatorAnswer == null) {
            Calculator.convert(state.searchQuery)
        } else null
    }
    val utilAnswer = if (state.settings.mathAndSettingsSearch) {
        state.calculatorAnswer ?: conversionAnswer
    } else null

    val grouped = remember(displayList, state.isSearching) {
        if (state.isSearching) emptyMap()
        else displayList
            .groupBy { it.label.firstOrNull()?.uppercaseChar() ?: '#' }
            .toSortedMap()
    }
    val letters        = remember(grouped) { grouped.keys.toList() }
    var scrubLetter by remember { mutableStateOf<Char?>(null) }
    var boxHeightPx by remember { mutableIntStateOf(0) }
    val gridState      = rememberLazyGridState()
    LaunchedEffect(state.isSearching, effectiveCategory) {
        gridState.scrollToItem(0)
    }
    val focusRequester = remember { FocusRequester() }
    val keyboardForFocus = LocalSoftwareKeyboardController.current
    LaunchedEffect(autoFocusSearch) {
        if (autoFocusSearch) {
            // Wait for the drawer field to attach before requesting focus.
            delay(80)
            runCatching { focusRequester.requestFocus() }
            keyboardForFocus?.show()
        }
    }
    val coroutineScope = rememberCoroutineScope()

    val letterPositions = remember(grouped, suggestedVisible) {
        buildMap {
            var pos = if (suggestedVisible) 1 else 0 // one full-span Suggested item sits on top
            grouped.forEach { (letter, apps) ->
                put(letter, pos)
                pos += 1 + apps.size
            }
        }
    }

    val currentLetter by remember(letters, letterPositions) {
        derivedStateOf {
            val idx = gridState.firstVisibleItemIndex
            letters.lastOrNull { (letterPositions[it] ?: 0) <= idx } ?: letters.firstOrNull()
        }
    }

    val dockPackages = remember(state.dockSlots) {
        state.dockSlots.mapNotNull { it?.packageName }.toSet()
    }
    val dockFull = activeDockSlots.size == dockColumns && activeDockSlots.all { it != null }

    val keyboard = LocalSoftwareKeyboardController.current

    // ImeAction.Go follows the visual priority of the rows nearest the pill:
    // util answer (copy) > settings shortcut > launcher shortcut > #1 app.
    val onSearchGo: () -> Unit = {
        keyboard?.hide()
        val settingsShortcut = if (state.settings.mathAndSettingsSearch) {
            state.shortcutResults.firstOrNull()
        } else null
        val launcherShortcut = state.launcherShortcuts.firstOrNull()
        when {
            utilAnswer != null -> clipboard.setText(AnnotatedString(utilAnswer))
            settingsShortcut != null -> launchSettingsShortcut(context, settingsShortcut.action)
            launcherShortcut != null -> onEvent(AuraEvent.LaunchShortcut(launcherShortcut))
            else -> state.searchResults.firstOrNull()
                ?.let { onEvent(AuraEvent.Launch(it.packageName)) }
        }
    }

    // Keep Home content (dock, clock, and its search pill) from bleeding through
    // the drawer. A mostly-opaque themed surface also preserves label contrast
    // while retaining a subtle wallpaper tint.
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Spacer(Modifier.height(8.dp))

            if (state.settings.searchBarPosition != "bottom") {
                DrawerSearchField(
                    query         = state.searchQuery,
                    onQueryChange = { onEvent(AuraEvent.Search(it)) },
                    onClear       = { onEvent(AuraEvent.ClearSearch) },
                    onGo          = onSearchGo,
                    focusRequester = focusRequester,
                    modifier      = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .onSizeChanged { boxHeightPx = it.height }
            ) {
                LazyVerticalGrid(
                    columns        = GridCells.Fixed(columns),
                    state          = gridState,
                    // Bottom-up search: #1 match lands directly above the pill.
                    reverseLayout  = state.isSearching,
                    contentPadding = PaddingValues(
                        start  = 8.dp,
                        end    = if (state.isSearching) 8.dp else 44.dp,
                        top    = 4.dp,
                        bottom = 16.dp
                    ),
                    verticalArrangement   = Arrangement.spacedBy(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier              = Modifier.fillMaxSize()
                ) {
                    if (state.isSearching) {
                        // With reverseLayout these first items sit closest to the pill:
                        // util answer first (Go copies it), then shortcuts, then #1 app.
                        utilAnswer?.let { answer ->
                            item(
                                key         = "calculator",
                                span        = { GridItemSpan(maxLineSpan) },
                                contentType = "calculator"
                            ) {
                                CalculatorRow(answer = answer) {
                                    clipboard.setText(AnnotatedString(answer))
                                }
                            }
                        }
                        if (state.settings.mathAndSettingsSearch) state.shortcutResults.forEach { shortcut ->
                            item(
                                key         = "shortcut_${shortcut.action}",
                                span        = { GridItemSpan(maxLineSpan) },
                                contentType = "shortcut"
                            ) {
                                ShortcutRow(shortcut, state.searchQuery)
                            }
                        }
                        state.launcherShortcuts.forEach { shortcut ->
                            item(
                                key         = "launcher_${shortcut.packageName}_${shortcut.id}",
                                span        = { GridItemSpan(maxLineSpan) },
                                contentType = "launcher_shortcut"
                            ) {
                                LauncherShortcutRow(shortcut) { onEvent(AuraEvent.LaunchShortcut(shortcut)) }
                            }
                        }
                        items(
                            items       = displayList,
                            key         = { it.packageName },
                            contentType = { "app" }
                        ) { app ->
                            AppGridItem(
                                app         = app,
                                pm          = pm,
                                inDock      = app.packageName in dockPackages,
                                dockFull    = dockFull,
                                onClick     = { onEvent(AuraEvent.Launch(app.packageName)) },
                                onUninstall = { onEvent(AuraEvent.Uninstall(app.packageName)) },
                                onAppInfo   = { onEvent(AuraEvent.ShowAppInfo(app.packageName)) },
                                onAddToDock = { onEvent(AuraEvent.StartDockAdd(app)) },
                                onAddToHome = { onEvent(AuraEvent.StartHomeAdd(app)) },
                                hasNotification = app.packageName in state.notifiedPackages,
                                highlightQuery = state.searchQuery,
                                isTopResult = utilAnswer == null &&
                                    !(state.settings.mathAndSettingsSearch && state.shortcutResults.isNotEmpty()) &&
                                    state.launcherShortcuts.isEmpty() &&
                                    app.packageName == state.searchResults.firstOrNull()?.packageName
                            )
                        }
                    } else {
                        if (suggestedVisible) {
                            item(
                                key         = "suggested",
                                span        = { GridItemSpan(maxLineSpan) },
                                contentType = "suggested"
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 8.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text  = "Suggested",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.Bold,
                                                color      = MaterialTheme.colorScheme.primary
                                            ),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text  = "On-device frecency",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        suggested.forEach { app ->
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                AppGridItem(
                                                    app         = app,
                                                    pm          = pm,
                                                    inDock      = app.packageName in dockPackages,
                                                    dockFull    = dockFull,
                                                    onClick     = { onEvent(AuraEvent.Launch(app.packageName)) },
                                                    onUninstall = { onEvent(AuraEvent.Uninstall(app.packageName)) },
                                                    onAppInfo   = { onEvent(AuraEvent.ShowAppInfo(app.packageName)) },
                                                    onAddToDock = { onEvent(AuraEvent.StartDockAdd(app)) },
                                                    onAddToHome = { onEvent(AuraEvent.StartHomeAdd(app)) },
                                                    hasNotification = app.packageName in state.notifiedPackages
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        grouped.forEach { (letter, apps) ->
                            item(
                                key  = "header_$letter",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "header"
                            ) {
                                Text(
                                    text     = letter.toString(),
                                    style    = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        color      = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.padding(
                                        start  = 8.dp,
                                        top    = 8.dp,
                                        bottom = 4.dp
                                    )
                                )
                            }
                            items(
                                items       = apps,
                                key         = { it.packageName },
                                contentType = { "app" }
                            ) { app ->
                                AppGridItem(
                                    app         = app,
                                    pm          = pm,
                                    inDock      = app.packageName in dockPackages,
                                    dockFull    = dockFull,
                                    onClick     = { onEvent(AuraEvent.Launch(app.packageName)) },
                                    onUninstall = { onEvent(AuraEvent.Uninstall(app.packageName)) },
                                    onAppInfo   = { onEvent(AuraEvent.ShowAppInfo(app.packageName)) },
                                    onAddToDock = { onEvent(AuraEvent.StartDockAdd(app)) },
                                    onAddToHome = { onEvent(AuraEvent.StartHomeAdd(app)) },
                                    hasNotification = app.packageName in state.notifiedPackages
                                )
                            }
                        }
                    }
                }

                // Floating preview bubble tracking the scrubbed letter (tap or drag).
                scrubLetter?.let { letter ->
                    val scrubIndex = letters.indexOf(letter)
                    val bubbleShiftPx = if (scrubIndex >= 0 && boxHeightPx > 0) {
                        ((scrubIndex + 0.5f) / letters.size - 0.5f) * boxHeightPx
                    } else 0f
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 48.dp)
                            .graphicsLayer { translationY = bubbleShiftPx }
                            .size(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.primary)
                    ) {
                        Text(
                            text  = letter.toString(),
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }

                // Alphabetical index bar: one unified tap+drag gesture per scrub,
                // TextHandleMove haptic detents as the letter changes, and the
                // previous scroll cancelled so scrubbing never queues stale jumps.
                if (!state.isSearching && letters.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .width(36.dp)
                            .padding(vertical = 8.dp)
                            .pointerInput(letters, letterPositions) {
                                var scrollJob: Job? = null
                                fun letterAt(y: Float): Char? {
                                    if (size.height <= 0 || letters.isEmpty()) return null
                                    val fraction = (y / size.height).coerceIn(0f, 1f)
                                    val idx = (fraction * letters.size).toInt()
                                        .coerceIn(0, letters.lastIndex)
                                    return letters[idx]
                                }
                                fun goTo(letter: Char) {
                                    val pos = letterPositions[letter] ?: return
                                    if (scrubLetter != letter) {
                                        scrubLetter = letter
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    scrollJob?.cancel()
                                    scrollJob = coroutineScope.launch { gridState.scrollToItem(pos) }
                                }
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    letterAt(down.position.y)?.let(::goTo)
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                            ?: break
                                        if (!change.pressed) break
                                        change.consume()
                                        letterAt(change.position.y)?.let(::goTo)
                                    }
                                    scrubLetter = null
                                }
                            },
                        verticalArrangement   = Arrangement.SpaceEvenly,
                        horizontalAlignment   = Alignment.CenterHorizontally
                    ) {
                        letters.forEach { letter ->
                            Text(
                                text  = letter.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize   = 10.sp,
                                    fontWeight = if (letter == currentLetter) FontWeight.ExtraBold
                                                 else FontWeight.Normal,
                                    color      = if (letter == currentLetter)
                                                     MaterialTheme.colorScheme.primary
                                                 else
                                                     MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                            )
                        }
                    }
                }
            }

            // Optional category chips (only when the categoryChips setting is on).
            if (categoryChipsOn && !state.isSearching && availableCategories.isNotEmpty()) {
                CategoryChipsRow(
                    categories = availableCategories,
                    selected = effectiveCategory,
                    onSelect = { selectedCategory = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                )
            }

            // Unified bottom-anchored search pill (same position as Home).
            if (state.settings.searchBarPosition == "bottom") {
                DrawerSearchField(
                    query         = state.searchQuery,
                    onQueryChange = { onEvent(AuraEvent.Search(it)) },
                    onClear       = { onEvent(AuraEvent.ClearSearch) },
                    onGo          = onSearchGo,
                    focusRequester = focusRequester,
                    modifier      = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .auraSearchSharedBounds()
                )
            }
        }
    }
}

/** The drawer's search pill, placed top or bottom per the searchBarPosition setting. */
@Composable
private fun DrawerSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onGo: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value         = query,
        onValueChange = onQueryChange,
        placeholder   = { Text("Search apps & shortcuts\u2026") },
        leadingIcon   = { Icon(Icons.Default.Search, null) },
        trailingIcon  = {
            if (query.isNotBlank()) {
                IconButton(onClick = onClear) {
                    Icon(Icons.Default.Clear, null)
                }
            }
        },
        singleLine      = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onGo() }),
        shape      = RoundedCornerShape(50),
        colors     = OutlinedTextFieldDefaults.colors(
            focusedContainerColor   = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
            unfocusedBorderColor    = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
        ),
        modifier = modifier.focusRequester(focusRequester)
    )
}

/** Category filter chips shown when the categoryChips setting is on. */
@Composable
private fun CategoryChipsRow(
    categories: List<Int>,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    fun labelFor(category: Int): String = when (category) {
        ApplicationInfo.CATEGORY_GAME -> "Games"
        ApplicationInfo.CATEGORY_AUDIO -> "Audio"
        ApplicationInfo.CATEGORY_VIDEO -> "Video"
        ApplicationInfo.CATEGORY_IMAGE -> "Images"
        ApplicationInfo.CATEGORY_SOCIAL -> "Social"
        ApplicationInfo.CATEGORY_NEWS -> "News"
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivity"
        ApplicationInfo.CATEGORY_ACCESSIBILITY -> "Accessibility"
        else -> "Other"
    }

    @Composable
    fun Chip(text: String, isSelected: Boolean, onClick: () -> Unit) {
        Surface(
            shape = RoundedCornerShape(50),
            color = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary
                           else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clickable(onClick = onClick)
        ) {
            Text(
                text  = text,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Chip("All", selected == null) { onSelect(null) }
        categories.forEach { category ->
            Chip(labelFor(category), selected == category) { onSelect(category) }
        }
    }
}

// ─── Grid item ────────────────────────────────────────────────────────────────

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppGridItem(
    app:         AppInfo,
    pm:          android.content.pm.PackageManager,
    inDock:      Boolean,
    dockFull:    Boolean,
    onClick:     () -> Unit,
    onUninstall: () -> Unit,
    onAppInfo:   () -> Unit,
    onAddToDock: () -> Unit,
    onAddToHome: () -> Unit,
    hasNotification: Boolean = false,
    highlightQuery: String = "",
    isTopResult: Boolean = false
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val icon: ImageBitmap? = rememberAppIcon(app.packageName, pm)
    val haptic = LocalHapticFeedback.current

    // Matched-character highlighting while searching (primary + extra bold).
    val primaryColor = MaterialTheme.colorScheme.primary
    val labelText = remember(app.label, highlightQuery, primaryColor) {
        if (highlightQuery.isBlank()) {
            AnnotatedString(app.label)
        } else {
            buildAnnotatedString {
                append(app.label)
                AppSearch.matchedRanges(highlightQuery, app.label).forEach { range ->
                    addStyle(
                        SpanStyle(color = primaryColor, fontWeight = FontWeight.ExtraBold),
                        start = range.first,
                        end = (range.last + 1).coerceAtMost(app.label.length)
                    )
                }
            }
        }
    }

    // Scale-down feedback on press — gives tactile confirmation before the menu appears.
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue  = if (isPressed) 0.88f else 1f,
        animationSpec = LauncherAnimations.IconPressSpring,
        label        = "item_press_scale"
    )

    Box {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier            = Modifier
                .scale(scale)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication        = null,   // custom scale replaces ripple
                    onClick           = onClick,
                    onLongClick       = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuExpanded = true
                    }
                )
                .padding(8.dp)
        ) {
            Box {
                if (icon != null) {
                    Image(
                        bitmap             = icon,
                        contentDescription = app.label,
                        modifier           = Modifier.size(52.dp)
                    )
                } else {
                    // Static placeholder while the icon loads. A per-tile infinite animation
                    // ran on every visible item, which costs frames at 120Hz.
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            )
                    )
                }
                if (hasNotification) NotificationDot()
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text      = labelText,
                style     = MaterialTheme.typography.labelSmall,
                maxLines  = 2,
                overflow  = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            if (isTopResult) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text  = "\u21B5 Open",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize   = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color      = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }

        DropdownMenu(
            expanded         = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.Default.OpenInNew,      null, modifier = Modifier.size(18.dp)) },
                text        = { Text("Open") },
                onClick     = { menuExpanded = false; onClick() }
            )
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.Default.Info,            null, modifier = Modifier.size(18.dp)) },
                text        = { Text("App info") },
                onClick     = { menuExpanded = false; onAppInfo() }
            )
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.Default.DeleteOutline,   null, modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.error) },
                text        = { Text("Uninstall", color = MaterialTheme.colorScheme.error) },
                onClick     = { menuExpanded = false; onUninstall() }
            )
            if (!inDock && !dockFull) {
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Default.AddCircleOutline, null, modifier = Modifier.size(18.dp)) },
                    text        = { Text("Add to Dock") },
                    onClick     = { menuExpanded = false; onAddToDock() }
                )
            }
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.Default.Home, null, modifier = Modifier.size(18.dp)) },
                text        = { Text("Add to Home") },
                onClick     = { menuExpanded = false; onAddToHome() }
            )
        }
    }
}

/** Shared pill styling for full-width search-result rows (util, settings, app shortcuts). */
@Composable
private fun Modifier.searchResultRow(onClick: () -> Unit): Modifier =
    fillMaxWidth()
        .clip(RoundedCornerShape(20.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
        .clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 14.dp)

@Composable
private fun CalculatorRow(answer: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.searchResultRow(onClick)
    ) {
        Text(
            text  = "= $answer",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                color      = MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier.weight(1f)
        )
        Text(
            text  = "\u21B5 Copy",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                color      = MaterialTheme.colorScheme.onSurfaceVariant
            )
        )
    }
}

@Composable
private fun ShortcutRow(shortcut: SettingsShortcut, query: String = "") {
    val context = LocalContext.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val titleText = remember(shortcut.title, query, primaryColor) {
        val title = "Open ${shortcut.title}"
        if (query.isBlank()) {
            AnnotatedString(title)
        } else {
            buildAnnotatedString {
                append(title)
                // Title starts after "Open " (5 chars); highlight the matched part of the title.
                AppSearch.matchedRanges(query, shortcut.title).forEach { range ->
                    addStyle(
                        SpanStyle(color = primaryColor, fontWeight = FontWeight.ExtraBold),
                        start = range.first + 5,
                        end = (range.last + 1 + 5).coerceAtMost(title.length)
                    )
                }
            }
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.searchResultRow { launchSettingsShortcut(context, shortcut.action) }
    ) {
        Icon(Icons.Default.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text(titleText, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Opens a system settings page. A device without that page is ignored instead of crashing. */
private fun launchSettingsShortcut(context: Context, action: String) {
    runCatching {
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
private fun LauncherShortcutRow(shortcut: LauncherShortcut, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.searchResultRow(onClick)
    ) {
        Icon(Icons.Default.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text(shortcut.label, style = MaterialTheme.typography.bodyLarge)
    }
}
