package dev.aura.launcher

import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.aura.launcher.data.cache.AppIndexCache
import dev.aura.launcher.ui.MainScreen
import dev.aura.launcher.ui.home.AuraEvent
import dev.aura.launcher.ui.home.AuraViewModel
import dev.aura.launcher.ui.home.SideEffect
import dev.aura.launcher.ui.navigation.NavigationTab
import dev.aura.launcher.ui.theme.AuraTheme
import dev.aura.launcher.ui.widgets.WidgetProviderPickerSheet
import dev.aura.launcher.widget.SafeAppWidgetHost
import dev.aura.launcher.widget.WIDGET_HOST_ID
import dev.aura.launcher.widget.widgetHostOptions
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var vm: AuraViewModel
    private lateinit var widgetHost: SafeAppWidgetHost
    private val widgetPickerVisible = mutableStateOf(false)

    // System Photo Picker: the user picks one image and the app receives only that
    // URI, so no READ_MEDIA_IMAGES / READ_EXTERNAL_STORAGE permission is needed.
    private val wallpaperLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { applyWallpaper(it) } }

    // Tracks the ID allocated for the in-flight binding/configuration flow.
    // Keep this field as the source of truth: platform activities are not
    // guaranteed to echo EXTRA_APPWIDGET_ID back when the user cancels.
    private var pendingWidgetId: Int = -1

    private val widgetBindLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val id = pendingWidgetId
        if (result.resultCode == RESULT_OK && id > 0) {
            completeWidgetBinding(id)
        } else {
            discardPendingWidget(id)
        }
    }

    private val widgetConfigLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val id = pendingWidgetId
        if (result.resultCode == RESULT_OK && id > 0) {
            pendingWidgetId = -1
            vm.onEvent(AuraEvent.AddWidget(id))
        } else {
            discardPendingWidget(id)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // The launcher is the Home app, so back on its root must never finish the Activity.
        // This callback is registered first, so any Compose BackHandler registered later
        // (drawer, settings, folders) still takes priority while it is enabled.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })
        pendingWidgetId = savedInstanceState?.getInt(STATE_PENDING_WIDGET_ID, -1) ?: -1
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)

        vm = ViewModelProvider(this, AuraViewModel.Factory(application))[AuraViewModel::class.java]
        widgetHost = SafeAppWidgetHost(this, WIDGET_HOST_ID)

        setContent {
            val state by vm.state.collectAsStateWithLifecycle()
            val dark = when (state.settings.darkThemeMode) {
                "light" -> false
                "dark"  -> true
                else    -> isSystemDark()
            }
            AuraTheme(darkTheme = dark, colorTheme = state.settings.colorTheme) {
                Box(modifier = androidx.compose.ui.Modifier.fillMaxSize()) {
                    MainScreen(
                        state = state,
                        onEvent = vm::onEvent,
                        widgetHost = widgetHost,
                        onAddWidget = { launchWidgetPicker() }
                    )
                    if (widgetPickerVisible.value) {
                        WidgetProviderPickerSheet(
                            onDismiss = { widgetPickerVisible.value = false },
                            onProviderSelected = { info ->
                                widgetPickerVisible.value = false
                                startWidgetBinding(info)
                            }
                        )
                    }
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.sideEffects.collect { effect ->
                    when (effect) {
                        SideEffect.PickWallpaper -> requestWallpaperFromGallery()
                        SideEffect.PickWidget -> launchWidgetPicker()
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(STATE_PENDING_WIDGET_ID, pendingWidgetId)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN) {
            vm.onEvent(AuraEvent.SelectTab(NavigationTab.HOME))
        }
    }

    override fun onStart() {
        super.onStart()
        runCatching { widgetHost.startListening() }
    }

    override fun onResume() {
        super.onResume()
        AppIndexCache.warmAsync(this)
    }

    override fun onStop() {
        super.onStop()
        runCatching { widgetHost.stopListening() }
    }

    private fun requestWallpaperFromGallery() {
        wallpaperLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    private fun applyWallpaper(uri: Uri) {
        runCatching {
            contentResolver.openInputStream(uri)?.use { stream ->
                WallpaperManager.getInstance(this).setStream(stream)
            }
        }
    }

    /** Opens Aura's provider list instead of Android's OEM widget-picker Activity. */
    private fun launchWidgetPicker() {
        widgetPickerVisible.value = true
    }

    private fun startWidgetBinding(info: AppWidgetProviderInfo) {
        if (pendingWidgetId != -1) return

        val provider = info.provider
        if (provider == null) {
            Log.w(TAG, "Selected widget provider has no component")
            return
        }

        val id = runCatching { widgetHost.allocateAppWidgetId() }.getOrElse { error ->
            Log.w(TAG, "Could not allocate an app-widget ID", error)
            return
        }
        if (id <= 0) {
            Log.w(TAG, "Android returned an invalid app-widget ID: $id")
            return
        }
        pendingWidgetId = id

        try {
            val options = widgetHostOptions()
            val manager = AppWidgetManager.getInstance(this)
            if (manager.bindAppWidgetIdIfAllowed(id, provider, options)) {
                completeWidgetBinding(id)
            } else {
                widgetBindLauncher.launch(
                    Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, options)
                    }
                )
            }
        } catch (error: Exception) {
            discardPendingWidget(id)
            Log.w(TAG, "Could not bind the selected widget provider", error)
        }
    }

    /** Continues after direct binding or Android's explicit binding-consent screen. */
    private fun completeWidgetBinding(id: Int) {
        val info = runCatching {
            AppWidgetManager.getInstance(this).getAppWidgetInfo(id)
        }.getOrNull()
        if (info == null) {
            discardPendingWidget(id)
            Log.w(TAG, "The selected widget was not bound (ID $id)")
            return
        }

        val configure = info.configure
        if (configure != null) {
            try {
                widgetConfigLauncher.launch(
                    Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                        component = configure
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    }
                )
            } catch (error: Exception) {
                discardPendingWidget(id)
                Log.w(TAG, "Could not launch widget configuration for ID $id", error)
            }
        } else {
            pendingWidgetId = -1
            vm.onEvent(AuraEvent.AddWidget(id))
        }
    }

    private fun discardPendingWidget(id: Int) {
        if (pendingWidgetId == id) pendingWidgetId = -1
        if (id > 0) runCatching { widgetHost.deleteAppWidgetId(id) }
    }

    private fun isSystemDark(): Boolean {
        val mode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mode == Configuration.UI_MODE_NIGHT_YES
    }

    companion object {
        private const val STATE_PENDING_WIDGET_ID = "pending_widget_id"
        private const val TAG = "AuraMainActivity"
    }
}
