package dev.aura.launcher.ui.navigation

/**
 * Logical destinations for the 2-axis spatial shell (handoff §4), not a
 * bottom-navigation bar: [WIDGETS] is the `-1` Aura Shelf pager page,
 * [HOME] is pager page 0, [APPS] is the vertical drawer layer, and
 * [SETTINGS] is a full-screen overlay. Kept as the ViewModel state type;
 * do not rename without migrating AuraViewModel/MainActivity/HomeTab.
 */
enum class NavigationTab { HOME, WIDGETS, APPS, SETTINGS }
