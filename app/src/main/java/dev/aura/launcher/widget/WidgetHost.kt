package dev.aura.launcher.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.os.Bundle
import androidx.compose.runtime.compositionLocalOf

const val WIDGET_HOST_ID = 1337

/** Activity-owned SafeAppWidgetHost provided to the Compose tree. */
val LocalWidgetHost = compositionLocalOf<SafeAppWidgetHost?> { null }

/** Options shared by Aura's provider chooser and Android's binding flow. */
fun widgetHostOptions(): Bundle = Bundle().apply {
    putInt(
        AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,
        AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
    )
}
