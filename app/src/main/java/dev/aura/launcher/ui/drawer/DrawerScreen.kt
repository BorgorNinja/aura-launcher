package dev.aura.launcher.ui.drawer

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import dev.aura.launcher.ui.animation.LauncherAnimations
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.aura.launcher.data.model.AppInfo
import dev.aura.launcher.ui.home.AuraEvent
import dev.aura.launcher.ui.home.AuraUiState
import dev.aura.launcher.ui.util.NotificationDot
import dev.aura.launcher.ui.util.rememberAppIcon
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.Home
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Settings
import android.content.Context
import android.content.Intent
import dev.aura.launcher.search.SettingsShortcut
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Star
import dev.aura.launcher.data.repository.LauncherShortcut

@Composable
fun DrawerScreen(
    state:   AuraUiState,
    onEvent: (AuraEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val pm          = LocalContext.current.packageManager
    val displayList = if (state.isSearching) state.searchResults else state.apps
    val columns     = state.settings.gridColumns

    val grouped = remember(displayList, state.isSearching) {
        if (state.isSearching) emptyMap()
        else displayList
            .groupBy { it.label.firstOrNull()?.uppercaseChar() ?: '#' }
            .toSortedMap()
    }
    val letters        = remember(grouped) { grouped.keys.toList() }
    var scrubLetter by remember { mutableStateOf<Char?>(null) }
    val gridState      = rememberLazyGridState()
    val coroutineScope = rememberCoroutineScope()

    val letterPositions = remember(grouped) {
        buildMap {
            var pos = 0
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
    val dockFull = state.dockSlots.all { it != null }

    val keyboard = LocalSoftwareKeyboardController.current

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value         = state.searchQuery,
                onValueChange = { onEvent(AuraEvent.Search(it)) },
                placeholder   = { Text("Search apps\u2026") },
                leadingIcon   = { Icon(Icons.Default.Search, null) },
                trailingIcon  = {
                    if (state.searchQuery.isNotBlank()) {
                        IconButton(onClick = { onEvent(AuraEvent.ClearSearch) }) {
                            Icon(Icons.Default.Clear, null)
                        }
                    }
                },
                singleLine      = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = {
                    keyboard?.hide()
                    state.searchResults.firstOrNull()?.let { onEvent(AuraEvent.Launch(it.packageName)) }
                }),
                shape      = RoundedCornerShape(50),
                colors     = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor   = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                    unfocusedBorderColor    = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )

            Spacer(Modifier.height(8.dp))

            Box(modifier = Modifier.weight(1f)) {
                LazyVerticalGrid(
                    columns        = GridCells.Fixed(columns),
                    state          = gridState,
                    contentPadding = PaddingValues(
                        start  = 8.dp,
                        end    = 28.dp,
                        top    = 4.dp,
                        bottom = 80.dp
                    ),
                    verticalArrangement   = Arrangement.spacedBy(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier              = Modifier.fillMaxSize()
                ) {
                    if (state.isSearching) {
                        state.calculatorAnswer?.let { answer ->
                            item(
                                key         = "calculator",
                                span        = { GridItemSpan(maxLineSpan) },
                                contentType = "calculator"
                            ) {
                                Text(
                                    text     = "= $answer",
                                    style    = MaterialTheme.typography.headlineSmall,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                )
                            }
                        }
                        state.shortcutResults.forEach { shortcut ->
                            item(
                                key         = "shortcut_${shortcut.action}",
                                span        = { GridItemSpan(maxLineSpan) },
                                contentType = "shortcut"
                            ) {
                                ShortcutRow(shortcut)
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
                                hasNotification = app.packageName in state.notifiedPackages
                            )
                        }
                    } else {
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

                // Preview bubble while the index is dragged.
                scrubLetter?.let { letter ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 40.dp)
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Text(
                            text  = letter.toString(),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                // Alphabetical index bar
                if (!state.isSearching && letters.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .width(24.dp)
                            .padding(vertical = 8.dp)
                            .pointerInput(letterPositions) {
                                detectVerticalDragGestures(
                                    onDragStart = { offset ->
                                        val fraction = (offset.y / size.height).coerceIn(0f, 1f)
                                        val idx = (fraction * letters.size).toInt().coerceIn(0, letters.lastIndex)
                                        val pos = letterPositions[letters[idx]] ?: return@detectVerticalDragGestures
                                        scrubLetter = letters[idx]
                                        coroutineScope.launch { gridState.scrollToItem(pos) }
                                    },
                                    onVerticalDrag = { change, _ ->
                                        val fraction = (change.position.y / size.height).coerceIn(0f, 1f)
                                        val idx = (fraction * letters.size).toInt().coerceIn(0, letters.lastIndex)
                                        val pos = letterPositions[letters[idx]] ?: return@detectVerticalDragGestures
                                        scrubLetter = letters[idx]
                                        coroutineScope.launch { gridState.scrollToItem(pos) }
                                    },
                                    onDragEnd = { scrubLetter = null },
                                    onDragCancel = { scrubLetter = null }
                                )
                            }
                            .pointerInput(letterPositions) {
                                detectTapGestures { offset ->
                                    val fraction = (offset.y / size.height).coerceIn(0f, 1f)
                                    val idx = (fraction * letters.size)
                                        .toInt()
                                        .coerceIn(0, letters.lastIndex)
                                    val pos = letterPositions[letters[idx]] ?: return@detectTapGestures
                                    coroutineScope.launch { gridState.scrollToItem(pos) }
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
    hasNotification: Boolean = false
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val icon: ImageBitmap? = rememberAppIcon(app.packageName, pm)
    val haptic = LocalHapticFeedback.current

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
                text      = app.label,
                style     = MaterialTheme.typography.labelSmall,
                maxLines  = 2,
                overflow  = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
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

@Composable
private fun ShortcutRow(shortcut: SettingsShortcut) {
    val context = LocalContext.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { launchSettingsShortcut(context, shortcut.action) }
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Icon(Icons.Default.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text("Open ${shortcut.title}", style = MaterialTheme.typography.bodyLarge)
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
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Icon(Icons.Default.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text(shortcut.label, style = MaterialTheme.typography.bodyLarge)
    }
}
