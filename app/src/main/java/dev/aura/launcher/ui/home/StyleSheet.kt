package dev.aura.launcher.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.aura.launcher.ui.settings.ColorThemePicker

/**
 * Live style sheet, opened from the Home long-press menu. Every control applies
 * immediately, so the launcher previews each change as it is made.
 */
@Composable
fun StyleSheet(state: AuraUiState, onEvent: (AuraEvent) -> Unit, onDismiss: () -> Unit) {
    val settings = state.settings
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Style", style = MaterialTheme.typography.titleLarge)
            Text(
                "Changes apply as you make them.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ColorThemePicker(
                currentTheme  = settings.colorTheme,
                onSelectTheme = { onEvent(AuraEvent.SetColorTheme(it)) }
            )

            Text("Appearance", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to "Auto", "light" to "Light", "dark" to "Dark").forEach { (mode, label) ->
                    FilterChip(
                        selected = settings.darkThemeMode == mode,
                        onClick  = { onEvent(AuraEvent.SetDarkTheme(mode)) },
                        label    = { Text(label) }
                    )
                }
            }

            Text("Drawer columns: ${settings.gridColumns}", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onEvent(AuraEvent.SetGridColumns(settings.gridColumns - 1)) }) {
                    Text("Fewer")
                }
                OutlinedButton(onClick = { onEvent(AuraEvent.SetGridColumns(settings.gridColumns + 1)) }) {
                    Text("More")
                }
            }

            OutlinedButton(onClick = { onDismiss(); onEvent(AuraEvent.PickWallpaper) }) {
                Text("Change wallpaper")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
