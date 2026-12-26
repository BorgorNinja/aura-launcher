package dev.aura.launcher.ui.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.aura.launcher.ui.home.AuraEvent
import dev.aura.launcher.ui.home.AuraUiState
import dev.aura.launcher.widget.LocalWidgetHost
import dev.aura.launcher.widget.SafeAppWidgetHostView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun WidgetDashboardScreen(
    state:       AuraUiState,
    onEvent:     (AuraEvent) -> Unit,
    onAddWidget: () -> Unit
) {
    val host    = LocalWidgetHost.current
    val context = LocalContext.current

    // Provider info comes from a binder call, so it is read off the main thread.
    // Composition only reads the finished map, instead of querying on every frame.
    // The display label is resolved in the same IO pass, so the long-press
    // menu never calls PackageManager during composition either.
    // (Handoff §7 prefers this pre-resolution in AuraViewModel; until the
    // ViewModel exposes a resolved WidgetSlotUi list, this is the async home.)
    var infosLoaded by remember { mutableStateOf(false) }
    val infos by produceState<Map<Int, Pair<AppWidgetProviderInfo, String>>>(emptyMap(), state.widgetIds) {
        value = withContext(Dispatchers.IO) {
            val manager = AppWidgetManager.getInstance(context)
            state.widgetIds.mapNotNull { id ->
                runCatching { manager.getAppWidgetInfo(id) }.getOrNull()?.let { info ->
                    val label = runCatching { info.loadLabel(context.packageManager)?.toString().orEmpty() }
                        .getOrDefault("")
                    id to (info to label)
                }
            }.toMap()
        }
        infosLoaded = true
    }

    // Order is kept in DataStore through AuraViewModel and survives relaunches.
    var displayedIds by remember { mutableStateOf(state.widgetIds) }
    LaunchedEffect(state.widgetIds) { displayedIds = state.widgetIds; infosLoaded = false }

    // Transparent so the wallpaper/scrim from MainScreen shows through the
    // shelf (handoff §3.3); content color stays pinned for legibility.
    Surface(
        modifier      = Modifier.fillMaxSize(),
        color         = Color.Transparent,
        contentColor  = MaterialTheme.colorScheme.onBackground
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .padding(bottom = 100.dp)
            ) {
                Text(
                    "−1 Aura Shelf",
                    style    = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color    = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp)
                )
                Text(
                    "Widgets",
                    style    = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(vertical = 12.dp)
                )
                if (dev.aura.launcher.BuildConfig.SPECIAL_ACCESS_FEATURES) {
                    NowPlayingCard()
                    NotificationDigestCard(enabled = state.settings.unreadSummary)
                }

                if (displayedIds.isEmpty() || host == null) {
                    WidgetEmptyState(onAdd = onAddWidget)
                } else {
                    displayedIds.forEachIndexed { index, widgetId ->
                        // Keyed by widget id so per-widget state (height, menu)
                        // follows the widget when the list is reordered.
                        key(widgetId) {
                            val resolved = infos[widgetId]
                            if (resolved != null) {
                                val (info, label) = resolved
                                HostedWidget(
                                    widgetId = widgetId,
                                    info     = info,
                                    label    = label,
                                    initialHeightDp = state.widgetHeights[widgetId] ?: info.minHeight.coerceIn(80, 400),
                                    onHeightChanged = { onEvent(AuraEvent.SetWidgetHeight(widgetId, it)) },
                                    isFirst  = index == 0,
                                    isLast   = index == displayedIds.lastIndex,
                                    onMoveUp = {
                                        val i = displayedIds.indexOf(widgetId)
                                        if (i > 0) {
                                            displayedIds = displayedIds.toMutableList().also { list ->
                                                val swap = list[i - 1]; list[i - 1] = list[i]; list[i] = swap
                                            }
                                            onEvent(AuraEvent.ReorderWidgets(displayedIds))
                                        }
                                    },
                                    onMoveDown = {
                                        val i = displayedIds.indexOf(widgetId)
                                        if (i in 0 until displayedIds.lastIndex) {
                                            displayedIds = displayedIds.toMutableList().also { list ->
                                                val swap = list[i + 1]; list[i + 1] = list[i]; list[i] = swap
                                            }
                                            onEvent(AuraEvent.ReorderWidgets(displayedIds))
                                        }
                                    },
                                    onRemove = {
                                        runCatching { host.deleteAppWidgetId(widgetId) }
                                        onEvent(AuraEvent.RemoveWidget(widgetId))
                                    }
                                )
                                Spacer(Modifier.height(12.dp))
                            } else if (infosLoaded) {
                                WidgetErrorCard(
                                    onRemove = {
                                        runCatching { host.deleteAppWidgetId(widgetId) }
                                        onEvent(AuraEvent.RemoveWidget(widgetId))
                                    }
                                )
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                    }
                }
            }

            FloatingActionButton(
                onClick        = onAddWidget,
                containerColor = MaterialTheme.colorScheme.primary,
                modifier       = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 24.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add widget")
            }
        }
    }
}

// ─── Hosted widget card ───────────────────────────────────────────────────────

@Composable
private fun HostedWidget(
    widgetId:   Int,
    info:       AppWidgetProviderInfo,
    label:      String,
    initialHeightDp: Int,
    onHeightChanged: (Int) -> Unit,
    isFirst:    Boolean,
    isLast:     Boolean,
    onMoveUp:   () -> Unit,
    onMoveDown: () -> Unit,
    onRemove:   () -> Unit
) {
    val host    = LocalWidgetHost.current ?: return
    val context = LocalContext.current
    var createFailed     by remember { mutableStateOf(false) }
    var showMenu         by remember { mutableStateOf(false) }
    var showRemoveDialog by remember { mutableStateOf(false) }
    val minHeight = info.minHeight.coerceIn(80, 1200)

    // Allocated height, adjustable from the long-press menu (Resize).
    // Per-widget size persistence needs a ViewModel/settings dep
    // (session-only for now, keyed by widget id).
    val resizeFloorDp = minHeight.toFloat()
    val resizeCeilDp  = info.maxHeight.takeIf { it > 0 }?.toFloat()?.coerceAtLeast(resizeFloorDp) ?: 1200f
    var heightDp by remember(widgetId) {
        mutableFloatStateOf(initialHeightDp.coerceIn(minHeight, resizeCeilDp).toFloat())
    }
    LaunchedEffect(initialHeightDp) {
        heightDp = initialHeightDp.coerceIn(minHeight, resizeCeilDp).toFloat()
    }
    val availableWidthDp = (LocalConfiguration.current.screenWidthDp - 48).coerceAtLeast(110)
    val hostViewState = remember(widgetId) { mutableStateOf<SafeAppWidgetHostView?>(null) }
    LaunchedEffect(widgetId, heightDp, availableWidthDp, hostViewState.value) {
        hostViewState.value?.updateSize(availableWidthDp, heightDp.toInt())
    }

    if (createFailed) {
        WidgetErrorCard(onRemove = onRemove)
        return
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        Card(
            shape  = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            // Long-press on the card frame opens the widget menu. Touches inside the
            // widget belong to the widget itself.
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = {}, onLongClick = { showMenu = true })
        ) {
            AndroidView<android.view.View>(
                factory = { ctx ->
                    try {
                        // SafeAppWidgetHostView wraps updateAppWidget() in try-catch, so
                        // RemoteViews inflation failures cannot propagate and kill the Activity.
                        (host.createView(ctx, widgetId, info) as SafeAppWidgetHostView).also {
                            it.onError = { createFailed = true }
                            hostViewState.value = it
                        }
                    } catch (e: Exception) {
                        createFailed = true
                        android.view.View(ctx)
                    }
                },
                update = { view ->
                    (view as? SafeAppWidgetHostView)?.let { hostViewState.value = it }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(heightDp.dp)
                    .padding(8.dp)
            )
        }

        // The same menu, behind a quiet button. Widgets can capture long-presses, so removal
        // must not depend on that gesture alone.
        IconButton(
            onClick  = { showMenu = true },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(40.dp)
        ) {
            Icon(
                Icons.Default.MoreVert,
                contentDescription = "Widget options",
                tint               = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    // Long-press menu (handoff §4): Remove / Reorder / Resize. No permanent
    // delete badge on the card; this sheet is the only place actions live.
    if (showMenu) {
        ModalBottomSheet(onDismissRequest = { showMenu = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(
                    text     = label,
                    style    = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                )
                WidgetMenuRow(
                    icon     = Icons.Default.Delete,
                    text     = "Remove widget",
                    tint     = MaterialTheme.colorScheme.error,
                    onClick  = { showMenu = false; showRemoveDialog = true }
                )
                WidgetMenuRow(
                    icon     = Icons.Default.KeyboardArrowUp,
                    text     = "Move up",
                    enabled  = !isFirst,
                    onClick  = { showMenu = false; onMoveUp() }
                )
                WidgetMenuRow(
                    icon     = Icons.Default.KeyboardArrowDown,
                    text     = "Move down",
                    enabled  = !isLast,
                    onClick  = { showMenu = false; onMoveDown() }
                )
                Text(
                    text     = "Resize · ${heightDp.toInt()}dp",
                    style    = MaterialTheme.typography.labelMedium,
                    color    = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
                WidgetMenuRow(
                    icon     = Icons.Default.Remove,
                    text     = "Smaller",
                    enabled  = heightDp > resizeFloorDp,
                    onClick  = {
                        showMenu = false
                        heightDp = (heightDp - 80f).coerceAtLeast(resizeFloorDp)
                        onHeightChanged(heightDp.toInt())
                    }
                )
                WidgetMenuRow(
                    icon     = Icons.Default.Add,
                    text     = "Larger",
                    enabled  = heightDp < resizeCeilDp,
                    onClick  = {
                        showMenu = false
                        heightDp = (heightDp + 80f).coerceAtMost(resizeCeilDp)
                        onHeightChanged(heightDp.toInt())
                    }
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showRemoveDialog) {
        AlertDialog(
            onDismissRequest = { showRemoveDialog = false },
            title            = { Text("Remove widget?") },
            text             = { Text("This widget will be removed from your shelf.") },
            confirmButton    = {
                TextButton(onClick = { showRemoveDialog = false; onRemove() }) { Text("Remove") }
            },
            dismissButton    = {
                TextButton(onClick = { showRemoveDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun WidgetMenuRow(
    icon:    ImageVector,
    text:    String,
    tint:    Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val rowColor = if (enabled) tint else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 16.dp)
    ) {
        Icon(icon, contentDescription = null, tint = rowColor)
        Spacer(Modifier.width(16.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = rowColor)
    }
}

// ─── Error card ───────────────────────────────────────────────────────────────

@Composable
private fun WidgetErrorCard(onRemove: () -> Unit) {
    Card(
        shape  = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier              = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.ErrorOutline, null,
                    tint     = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Widget unavailable",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                    Text("This widget could not be loaded.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant))
                }
            }
            TextButton(onClick = onRemove) {
                Text("Remove", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

// ─── Empty state ──────────────────────────────────────────────────────────────

@Composable
private fun WidgetEmptyState(onAdd: () -> Unit) {
    Card(
        shape    = RoundedCornerShape(24.dp),
        colors   = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier            = Modifier.fillMaxWidth().padding(40.dp)
        ) {
            Icon(Icons.Default.Widgets, null,
                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(16.dp))
            Text("No widgets yet",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(8.dp))
            Text("Tap + to add widgets to your shelf.",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant))
            Spacer(Modifier.height(20.dp))
            Button(onClick = onAdd) { Text("Add widget") }
        }
    }
}
