package dev.aura.launcher.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.compositionLocalOf

const val WIDGET_HOST_ID = 1337

/** Activity-owned SafeAppWidgetHost provided to the Compose tree. */
val LocalWidgetHost = compositionLocalOf<SafeAppWidgetHost?> { null }

/**
 * Builds the system widget-picker request for a home-screen host.
 *
 * Supplying the host category in the options bundle gives OEM picker
 * implementations the context needed to filter providers correctly. The
 * app-widget service returns a positive ID for a valid allocation; fail here
 * rather than launching the picker with an invalid ID if the service is
 * unavailable.
 */
fun widgetPickerIntent(host: SafeAppWidgetHost): Intent {
    val id = host.allocateAppWidgetId()
    check(id > 0) { "Android did not allocate a valid app-widget ID (got $id)" }

    val options = Bundle().apply {
        putInt(
            AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,
            AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
        )
    }

    return Intent(AppWidgetManager.ACTION_APPWIDGET_PICK).apply {
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, options)
    }
}
