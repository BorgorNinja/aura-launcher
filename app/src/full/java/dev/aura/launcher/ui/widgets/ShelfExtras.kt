package dev.aura.launcher.ui.widgets

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.aura.launcher.service.NotificationDotService

private data class ShelfMediaState(
    val title: String = "",
    val artist: String = "",
    val playing: Boolean = false
)

/**
 * Current media session from the OS. Android only lets a launcher enumerate
 * active sessions when its notification listener is enabled; the full flavor
 * uses that public platform contract and never reads notification text.
 */
@Composable
fun NowPlayingCard() {
    val context = LocalContext.current
    val listenerComponent = remember(context) {
        ComponentName(context, NotificationDotService::class.java)
    }
    val manager = remember(context) {
        context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    }
    val mediaState = remember { mutableStateOf(ShelfMediaState()) }
    val mediaController = remember { mutableStateOf<MediaController?>(null) }
    val hasAccess = remember(context) { mutableStateOf(NotificationDotService.isEnabled(context)) }

    DisposableEffect(manager, listenerComponent) {
        var selected: MediaController? = null
        val callback = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) {
                mediaState.value = mediaState.value.copy(
                    title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
                    artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
                )
            }

            override fun onPlaybackStateChanged(state: PlaybackState?) {
                mediaState.value = mediaState.value.copy(
                    playing = state?.state == PlaybackState.STATE_PLAYING
                )
            }
        }

        fun adopt(next: MediaController?) {
            if (selected?.sessionToken != next?.sessionToken) {
                selected?.unregisterCallback(callback)
                selected = next
                mediaController.value = next
                next?.registerCallback(callback, Handler(Looper.getMainLooper()))
            }
            val metadata = next?.metadata
            val playback = next?.playbackState
            mediaState.value = ShelfMediaState(
                title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
                artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
                playing = playback?.state == PlaybackState.STATE_PLAYING
            )
        }

        val listener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            val active = controllers.orEmpty()
            adopt(
                active.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                    ?: active.firstOrNull()
            )
        }

        if (hasAccess.value) {
            try {
                manager.addOnActiveSessionsChangedListener(listener, listenerComponent)
                val sessions = manager.getActiveSessions(listenerComponent)
                val selectedSession = sessions.firstOrNull {
                    it.playbackState?.state == PlaybackState.STATE_PLAYING
                } ?: sessions.firstOrNull()
                adopt(selectedSession)
            } catch (_: SecurityException) {
                hasAccess.value = false
                adopt(null)
            }
        }

        onDispose {
            runCatching { manager.removeOnActiveSessionsChangedListener(listener) }
            selected?.unregisterCallback(callback)
        }
    }

    val current = mediaState.value
    val controller = mediaController.value
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.82f)
        )
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                "NOW PLAYING",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            )
            Spacer(Modifier.height(8.dp))
            if (!hasAccess.value) {
                Text("Media controls need notification access.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text("Enable access") }
            } else {
                Text(
                    current.title.ifBlank { "Nothing is playing" },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (current.artist.isNotBlank()) {
                    Text(
                        current.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(enabled = controller != null, onClick = {
                        runCatching { controller?.transportControls?.skipToPrevious() }
                    }) { Icon(Icons.Default.SkipPrevious, contentDescription = "Previous") }
                    IconButton(enabled = controller != null, onClick = {
                        runCatching {
                            if (current.playing) controller?.transportControls?.pause()
                            else controller?.transportControls?.play()
                        }
                    }) {
                        Icon(
                            if (current.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (current.playing) "Pause" else "Play"
                        )
                    }
                    IconButton(enabled = controller != null, onClick = {
                        runCatching { controller?.transportControls?.skipToNext() }
                    }) { Icon(Icons.Default.SkipNext, contentDescription = "Next") }
                }
            }
        }
    }
}

@Composable
fun NotificationDigestCard(enabled: Boolean) {
    if (!enabled) return
    val context = LocalContext.current
    val count by NotificationDotService.activeNotificationCount.collectAsState()
    val access = remember(context) { NotificationDotService.isEnabled(context) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.82f)
        )
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                "NOTIFICATION SUMMARY",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            )
            Spacer(Modifier.height(6.dp))
            if (!access) {
                Text("Enable notification access to show the active count.", style = MaterialTheme.typography.bodySmall)
                Button(onClick = {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text("Enable access") }
            } else {
                Text(
                    if (count == 1) "1 active notification" else "$count active notifications",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    "Count only. Message previews are not collected.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
