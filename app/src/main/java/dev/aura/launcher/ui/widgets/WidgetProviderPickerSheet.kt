package dev.aura.launcher.ui.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.os.Build
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private data class WidgetProviderEntry(
    val info: AppWidgetProviderInfo,
    val key: String,
    val label: String,
    val appLabel: String,
    val description: String
)

/**
 * Aura-owned provider chooser. It deliberately does not launch
 * ACTION_APPWIDGET_PICK: some OEM implementations crash while inflating
 * their own provider-selection layout.
 *
 * Binding consent and optional provider configuration remain Activity-owned
 * flows after the user chooses a provider here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetProviderPickerSheet(
    onDismiss: () -> Unit,
    onProviderSelected: (AppWidgetProviderInfo) -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }

    // AppWidgetManager and PackageManager lookups can involve binder/resource
    // work. Resolve labels off the main thread and keep composition read-only.
    val providers by produceState<List<WidgetProviderEntry>?>(initialValue = null, context) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val packageManager = context.packageManager
                AppWidgetManager.getInstance(context).installedProviders
                    .mapNotNull { info ->
                        val component = info.provider ?: return@mapNotNull null
                        val label = runCatching {
                            info.loadLabel(packageManager)
                        }.getOrNull()?.takeIf { it.isNotBlank() }
                            ?: component.className.substringAfterLast('.')
                        val appLabel = runCatching {
                            packageManager.getApplicationLabel(
                                packageManager.getApplicationInfo(component.packageName, 0)
                            ).toString()
                        }.getOrDefault(component.packageName)
                        val description = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            runCatching { info.loadDescription(context)?.toString().orEmpty() }
                                .getOrDefault("")
                        } else {
                            ""
                        }
                        WidgetProviderEntry(
                            info = info,
                            key = component.flattenToString(),
                            label = label,
                            appLabel = appLabel,
                            description = description
                        )
                    }
                    .distinctBy { it.key }
                    .sortedWith(
                        compareBy<WidgetProviderEntry>(
                            { it.appLabel.lowercase(Locale.getDefault()) },
                            { it.label.lowercase(Locale.getDefault()) }
                        )
                    )
            }.getOrDefault(emptyList())
        }
    }

    val filteredProviders = remember(providers, query) {
        val needle = query.trim().lowercase(Locale.getDefault())
        providers.orEmpty().filter { entry ->
            needle.isEmpty() ||
                entry.label.lowercase(Locale.getDefault()).contains(needle) ||
                entry.appLabel.lowercase(Locale.getDefault()).contains(needle) ||
                entry.description.lowercase(Locale.getDefault()).contains(needle) ||
                entry.key.lowercase(Locale.getDefault()).contains(needle)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Add a widget",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "Choose a widget to add to your Aura shelf.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Search widgets") },
                leadingIcon = { androidx.compose.material3.Icon(Icons.Default.Search, contentDescription = null) }
            )

            when {
                providers == null -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                providers.isNullOrEmpty() -> {
                    Text(
                        text = "No installed widgets were found.",
                        modifier = Modifier.padding(vertical = 28.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                filteredProviders.isEmpty() -> {
                    Text(
                        text = "No widgets match “$query”.",
                        modifier = Modifier.padding(vertical = 28.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 520.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filteredProviders, key = { it.key }) { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onProviderSelected(entry.info) }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AndroidView(
                                        factory = { viewContext ->
                                            ImageView(viewContext).apply {
                                                scaleType = ImageView.ScaleType.FIT_CENTER
                                            }
                                        },
                                        update = { imageView ->
                                            val icon = runCatching {
                                                entry.info.loadIcon(
                                                    context,
                                                    context.resources.displayMetrics.densityDpi
                                                )
                                            }.getOrNull()
                                            imageView.setImageDrawable(
                                                icon ?: context.getDrawable(android.R.drawable.sym_def_app_icon)
                                            )
                                        },
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = entry.description.ifBlank { entry.appLabel },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                androidx.compose.material3.Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Add ${entry.label}",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
