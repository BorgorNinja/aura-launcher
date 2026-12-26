package dev.aura.launcher.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Lightweight glass-style container.
 *
 * Uses the active light/dark Material surface with translucency and a hairline
 * outline. It intentionally avoids per-frame backdrop blur so scrolling and
 * launcher transitions stay inexpensive on mid-range devices.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    onClick: (() -> Unit)? = null,
    glass: Boolean = true,
    content: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val glassColor = if (glass) colors.surface.copy(alpha = 0.78f) else Color.Transparent
    val glassBorder = if (glass) BorderStroke(1.dp, colors.outline.copy(alpha = 0.22f)) else null

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = glassColor,
            contentColor = colors.onSurface,
            border = glassBorder,
            tonalElevation = 0.dp,
            content = content
        )
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = glassColor,
            contentColor = colors.onSurface,
            border = glassBorder,
            tonalElevation = 0.dp,
            content = content
        )
    }
}
