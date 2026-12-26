package dev.aura.launcher.update

import androidx.compose.runtime.Composable

/**
 * Public builds ship without the in-app updater: no INTERNET, no
 * REQUEST_INSTALL_PACKAGES, no DownloadManager or APK install intents. The real
 * implementation lives in src/full and is only compiled into the full flavor.
 */
@Composable
fun AppUpdaterCard() {}
