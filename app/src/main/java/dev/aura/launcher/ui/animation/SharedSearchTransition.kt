@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package dev.aura.launcher.ui.animation

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/**
 * Shared search-field bounds are provided by the root shell so the Home pill and
 * Drawer text field can match even though they live in separate composables.
 */
val LocalAuraSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalAuraAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Applies the same shared bounds to the Home pill and Drawer search field. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.auraSearchSharedBounds(): Modifier {
    val sharedScope = LocalAuraSharedTransitionScope.current ?: return this
    val visibilityScope = LocalAuraAnimatedVisibilityScope.current ?: return this

    return with(sharedScope) {
        this@auraSearchSharedBounds.sharedBounds(
            sharedContentState = rememberSharedContentState(key = "aura-search-field"),
            animatedVisibilityScope = visibilityScope,
            enter = fadeIn(),
            exit = fadeOut()
        )
    }
}
