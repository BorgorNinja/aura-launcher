package dev.aura.launcher.ui.home

import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.aura.launcher.data.model.AppInfo
import dev.aura.launcher.data.model.HomeCell
import dev.aura.launcher.ui.theme.GlassSurface
import dev.aura.launcher.ui.util.rememberAppIcon
import dev.aura.launcher.util.LocalLightWallpaper
import dev.aura.launcher.util.LightWallpaperLabel
import dev.aura.launcher.util.LightWallpaperLabelShadow

private val LabelShadow = Shadow(color = Color.Black.copy(alpha = 0.5f), blurRadius = 4f)

/**
 * The Home workspace grid reflows its persisted cells into [columns] columns. When [editing] is true,
 * a tap means "place or move here" instead of "open".
 */
@Composable
fun HomeGrid(
    cells:        List<HomeCell?>,
    apps:         List<AppInfo>,
    pm:           PackageManager,
    editing:      Boolean,
    movingIndex:  Int?,
    onTap:        (Int) -> Unit,
    onLaunch:     (String) -> Unit,
    onLongPress:  (Int) -> Unit,
    onOpenFolder: (Int) -> Unit,
    // Spec default is labels on for the workspace grid (handoff §6 showHomeLabels=on);
    // AuraSettings has no such field yet, so this defaults true until that field lands
    // (see cross-file dependency in the HomeTab report) — then HomeTab passes it through.
    showLabels: Boolean = true,
    iconScale: Float = 1f,
    columns: Int = HomeCell.COLUMNS,
    // Long-press on an empty cell: the cells cover most of the canvas, so the
    // parent Box in HomeTab never sees those gestures — route them here instead.
    onLongPressEmpty: () -> Unit = {},
    modifier:     Modifier = Modifier
) {
    val labels = remember(apps) { apps.associate { it.packageName to it.label } }

    val safeColumns = columns.coerceIn(3, 6)
    val rows = (cells.size + safeColumns - 1) / safeColumns

    Column(modifier = modifier) {
        for (row in 0 until rows) {
            Row(
                modifier          = Modifier.fillMaxWidth().weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (col in 0 until safeColumns) {
                    val index = row * safeColumns + col
                    if (index < cells.size) {
                        HomeCellView(
                            cell         = cells[index],
                            index        = index,
                            labels       = labels,
                            pm           = pm,
                            editing      = editing,
                            moving       = movingIndex == index,
                            onTap        = onTap,
                            onLaunch     = onLaunch,
                            onLongPress  = onLongPress,
                            onOpenFolder = onOpenFolder,
                            showLabels   = showLabels,
                            iconScale    = iconScale,
                            onLongPressEmpty = onLongPressEmpty,
                            modifier     = Modifier.weight(1f).fillMaxHeight()
                        )
                    } else {
                        Spacer(Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeCellView(
    cell:         HomeCell?,
    index:        Int,
    labels:       Map<String, String>,
    pm:           PackageManager,
    editing:      Boolean,
    moving:       Boolean,
    onTap:        (Int) -> Unit,
    onLaunch:     (String) -> Unit,
    onLongPress:  (Int) -> Unit,
    onOpenFolder: (Int) -> Unit,
    showLabels:   Boolean,
    iconScale:    Float = 1f,
    onLongPressEmpty: () -> Unit,
    modifier:     Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .padding(4.dp)
            .clip(shape)
            .combinedClickable(
                onClick = {
                    when {
                        editing          -> onTap(index)
                        cell == null     -> Unit
                        cell.isFolder    -> onOpenFolder(index)
                        else             -> onLaunch(cell.packages.first())
                    }
                },
                onLongClick = {
                    when {
                        editing       -> Unit // placing/moving: a long-press must not open the Home menu
                        cell != null  -> onLongPress(index)
                        else          -> onLongPressEmpty() // empty canvas: hidden Home menu (HomeTab)
                    }
                }
            )
    ) {
        if (cell == null) {
            if (editing) EmptyTarget()
        } else if (cell.isFolder) {
            FolderIcon(cell.packages, pm, showLabels)
        } else {
            val packageName = cell.packages.first()
            AppTile(packageName, labels[packageName].orEmpty(), pm, showLabels, iconScale)
        }
        if (moving) {
            Box(Modifier.matchParentSize().border(2.dp, MaterialTheme.colorScheme.primary, shape))
        }
    }
}

@Composable
private fun EmptyTarget() {
    Box(
        Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
    )
}

@Composable
private fun AppTile(packageName: String, label: String, pm: PackageManager, showLabels: Boolean = true, iconScale: Float = 1f) {
    val light = LocalLightWallpaper.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val icon = rememberAppIcon(packageName, pm)
        if (icon != null) {
            Image(bitmap = icon, contentDescription = label, modifier = Modifier.size((52f * iconScale).dp))
        } else {
            Box(Modifier.size((52f * iconScale).dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))
        }
        if (showLabels) {
            Spacer(Modifier.height(4.dp))
            Text(
                text      = label,
                style     = MaterialTheme.typography.labelSmall.copy(
                    color  = if (light) LightWallpaperLabel else Color.White,
                    shadow = if (light) LightWallpaperLabelShadow else LabelShadow
                ),
                maxLines  = 1,
                overflow  = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** A folder shows up to four of its apps in a 2×2 preview. */
@Composable
private fun FolderIcon(packages: List<String>, pm: PackageManager, showLabels: Boolean = true) {
    val light = LocalLightWallpaper.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            verticalArrangement   = Arrangement.SpaceEvenly,
            horizontalAlignment   = Alignment.CenterHorizontally,
            modifier = Modifier
                .size(60.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f))
                .padding(6.dp)
        ) {
            for (row in 0 until 2) {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment     = Alignment.CenterVertically
                ) {
                    for (col in 0 until 2) {
                        val packageName = packages.getOrNull(row * 2 + col)
                        if (packageName != null) {
                            MiniIcon(packageName, pm)
                        } else {
                            Spacer(Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
        if (showLabels) {
            Spacer(Modifier.height(4.dp))
            Text(
                text     = "Folder",
                style    = MaterialTheme.typography.labelSmall.copy(
                    color  = if (light) LightWallpaperLabel else Color.White,
                    shadow = if (light) LightWallpaperLabelShadow else LabelShadow
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MiniIcon(packageName: String, pm: PackageManager) {
    val icon = rememberAppIcon(packageName, pm)
    if (icon != null) {
        Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(22.dp).clip(CircleShape))
    } else {
        Spacer(Modifier.size(22.dp))
    }
}

/**
 * Opened by tapping a folder: a thumb-anchored glass overlay (preview
 * `#folder-overlay`) with the folder's apps as a 4-wide grid. Tap launches,
 * long-press removes from the folder (same action the old row's X gave).
 * HomeCell has no name field yet, so the title stays "Folder" — naming
 * folders needs a model/codec change (cross-file dependency, see report).
 */
@Composable
fun FolderSheet(
    cell:      HomeCell,
    apps:      List<AppInfo>,
    pm:        PackageManager,
    onDismiss: () -> Unit,
    onLaunch:  (String) -> Unit,
    onRemove:  (String) -> Unit
) {
    val labels = remember(apps) { apps.associate { it.packageName to it.label } }
    val rows = remember(cell.packages) { cell.packages.chunked(4) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        GlassSurface(
            shape    = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Folder", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                Text(
                    "Tap to open · long-press to remove",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                rows.forEach { rowPackages ->
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment     = Alignment.Top,
                        modifier              = Modifier.fillMaxWidth()
                    ) {
                        rowPackages.forEach { packageName ->
                            FolderTile(
                                packageName = packageName,
                                label       = labels[packageName] ?: packageName,
                                pm          = pm,
                                onLaunch    = { onLaunch(packageName) },
                                onRemove    = { onRemove(packageName) },
                                modifier    = Modifier.weight(1f)
                            )
                        }
                        // Pad a short last row so tiles keep their grid columns.
                        repeat(4 - rowPackages.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun FolderTile(
    packageName: String,
    label:       String,
    pm:          PackageManager,
    onLaunch:    () -> Unit,
    onRemove:    () -> Unit,
    modifier:    Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onLaunch, onLongClick = onRemove)
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        val icon = rememberAppIcon(packageName, pm)
        if (icon != null) {
            Image(bitmap = icon, contentDescription = label, modifier = Modifier.size(48.dp))
        } else {
            Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style     = MaterialTheme.typography.labelSmall,
            maxLines  = 1,
            overflow  = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/** Status pill shown while the user is placing or moving an app. */
@Composable
fun HomeEditBanner(
    text:           String,
    onCancel:       () -> Unit,
    secondaryLabel: String? = null,
    onSecondary:    (() -> Unit)? = null
) {
    GlassSurface(
        shape    = RoundedCornerShape(50),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
        ) {
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            if (secondaryLabel != null && onSecondary != null) {
                TextButton(onClick = onSecondary) {
                    Text(secondaryLabel, color = MaterialTheme.colorScheme.error)
                }
            }
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    }
}
