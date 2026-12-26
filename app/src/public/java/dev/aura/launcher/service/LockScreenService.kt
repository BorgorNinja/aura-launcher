package dev.aura.launcher.service

import android.content.Context

/** No-op implementation included in the privacy-first public distribution. */
class LockScreenService private constructor() {
    companion object {
        fun lock(): Boolean = false
        fun expandNotifications(): Boolean = false
        fun isEnabled(context: Context): Boolean = false
        fun openSettings(context: Context) = Unit
    }
}
