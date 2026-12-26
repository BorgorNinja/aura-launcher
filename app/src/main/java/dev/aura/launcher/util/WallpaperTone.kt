package dev.aura.launcher.util

import android.app.WallpaperColors
import androidx.annotation.RequiresApi
import android.app.WallpaperManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext

/** Label colour on a light wallpaper: dark text, with a white halo for contrast. */
val LightWallpaperLabel: Color = Color(0xFF1B1B1F)
val LightWallpaperLabelShadow = Shadow(color = Color.White.copy(alpha = 0.6f), blurRadius = 4f)

/** True when the wallpaper is light, so labels should be dark. Defaults to light-on-dark labels. */
val LocalLightWallpaper = compositionLocalOf { false }

/**
 * Whether the system wallpaper is light, from the platform's dark-text hint. Follows wallpaper
 * changes. The colour APIs need API 27; below that the wallpaper is treated as dark.
 */
@Composable
fun rememberLightWallpaper(): Boolean {
    val context = LocalContext.current
    var light by remember { mutableStateOf(false) }
    DisposableEffect(context) {
        if (Build.VERSION.SDK_INT < 27) {
            return@DisposableEffect onDispose { }
        }
        val manager = WallpaperManager.getInstance(context)
        val listener = WallpaperManager.OnColorsChangedListener { colors, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) {
                light = colors.hasDarkTextHint()
            }
        }
        light = manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM).hasDarkTextHint()
        manager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
        onDispose { manager.removeOnColorsChangedListener(listener) }
    }
    return light
}

/**
 * Whether these colours describe a light wallpaper. API 31 exposes the platform's dark-text hint;
 * on API 27 to 30 the primary colour's luminance decides.
 */
@RequiresApi(27)
private fun WallpaperColors?.hasDarkTextHint(): Boolean {
    if (this == null) return false
    return if (Build.VERSION.SDK_INT >= 31) {
        (colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
    } else {
        primaryColor.luminance() > 0.5f
    }
}

/**
 * A soft tint over the top and bottom edges, the opposite of the label colour, behind the
 * content. It lifts the label contrast without covering the wallpaper in the middle.
 */
@Composable
fun WallpaperScrim(light: Boolean, modifier: Modifier = Modifier) {
    val tint = if (light) Color.White else Color.Black
    val edge = tint.copy(alpha = 0.22f)
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                colorStops = arrayOf(0f to edge, 0.3f to Color.Transparent, 0.7f to Color.Transparent, 1f to edge)
            )
        )
    )
}
