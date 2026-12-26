package dev.aura.launcher

import android.app.WallpaperManager
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.appwidget.AppWidgetManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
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
import dev.aura.launcher.widget.LocalWidgetHost
import dev.aura.launcher.widget.SafeAppWidgetHost
import dev.aura.launcher.widget.WIDGET_HOST_ID
import dev.aura.launcher.widget.widgetPickerIntent
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var vm: AuraViewModel
    private lateinit var widgetHost: SafeAppWidgetHost

    // System Photo Picker: the user picks one image and the app receives only that
    // URI, so no READ_MEDIA_IMAGES / READ_EXTERNAL_STORAGE permission is needed.
    private val wallpaperLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { applyWallpaper(it) } }

    // Tracks the widget ID allocated for the in-flight picker/configure flow.
    // Read from this field, not result.data — the system picker/configure
    // activity is not guaranteed to echo EXTRA_APPWIDGET_ID back on cancel,
    // which previously meant a cancelled flow could never clean up the ID
    // it had already allocated on the host.
    private var pendingWidgetId: Int = -1

    private val widgetPickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val id = pendingWidgetId
        pendingWidgetId = -1
        if (result.resultCode != RESULT_OK || id == -1) {
            if (id != -1) runCatching { widgetHost.deleteAppWidgetId(id) }
            return@registerForActivityResult
        }
        val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)
        if (info?.configure != null) {
            pendingWidgetId = id
            widgetConfigLauncher.launch(
                Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                    component = info.configure
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                }
            )
        } else {
            vm.onEvent(AuraEvent.AddWidget(id))
        }
    }

    private val widgetConfigLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val id = pendingWidgetId
        pendingWidgetId = -1
        if (result.resultCode == RESULT_OK && id != -1) {
            vm.onEvent(AuraEvent.AddWidget(id))
        } else if (id != -1) {
            runCatching { widgetHost.deleteAppWidgetId(id) }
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

        vm         = ViewModelProvider(this, AuraViewModel.Factory(application))[AuraViewModel::class.java]
        widgetHost = SafeAppWidgetHost(this, WIDGET_HOST_ID)

        setContent {
            val state by vm.state.collectAsStateWithLifecycle()
            val dark = when (state.settings.darkThemeMode) {
                "light" -> false
                "dark"  -> true
                else    -> isSystemDark()
            }
            AuraTheme(darkTheme = dark, colorTheme = state.settings.colorTheme) {
                MainScreen(
                    state       = state,
                    onEvent     = vm::onEvent,
                    widgetHost  = widgetHost,
                    onAddWidget = { launchWidgetPicker() }
                )
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.sideEffects.collect { effect ->
                    when (effect) {
                        SideEffect.PickWallpaper -> requestWallpaperFromGallery()
                        SideEffect.PickWidget    -> launchWidgetPicker()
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

    private fun launchWidgetPicker() {
        try {
            val intent = widgetPickerIntent(widgetHost)
            pendingWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
            widgetPickerLauncher.launch(intent)
        } catch (error: Exception) {
            val allocatedId = pendingWidgetId
            pendingWidgetId = -1
            if (allocatedId != -1) runCatching { widgetHost.deleteAppWidgetId(allocatedId) }
            android.util.Log.w("AuraMainActivity", "Could not launch widget picker", error)
        }
    }

    private fun isSystemDark(): Boolean {
        val mode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mode == Configuration.UI_MODE_NIGHT_YES
    }

    companion object {
        private const val STATE_PENDING_WIDGET_ID = "pending_widget_id"
    }

}

