package dev.aura.launcher.ui.widgets

import androidx.compose.runtime.Composable

/** Public flavor has no notification listener or media-session special access. */
@Composable
fun NowPlayingCard() = Unit

@Composable
fun NotificationDigestCard(enabled: Boolean) = Unit
