package dev.aura.launcher.service

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** No-op implementation included in the privacy-first public distribution. */
class NotificationDotService private constructor() {
    companion object {
        private val emptyConnected = MutableStateFlow(false)
        private val emptyPackages = MutableStateFlow<Set<String>>(emptySet())
        private val emptyCount = MutableStateFlow(0)

        val connected: StateFlow<Boolean> = emptyConnected.asStateFlow()
        val activePackages: StateFlow<Set<String>> = emptyPackages.asStateFlow()
        val activeNotificationCount: StateFlow<Int> = emptyCount.asStateFlow()

        fun isEnabled(context: Context): Boolean = false
        fun openSettings(context: Context) = Unit
    }
}
