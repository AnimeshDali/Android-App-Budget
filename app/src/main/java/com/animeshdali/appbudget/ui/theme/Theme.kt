// The theme. Builds both schemes from Color.kt and applies the type and the shapes.
// Input  is the content to draw.
// Output is that content, inside MaterialTheme.
// Usage: wrap the whole app in AppBudgetTheme { ... }, in MainActivity and in any preview
//   or screenshot test, so every surface is drawn from one place.
//
// Dynamic colour is deliberately not offered. It takes the palette from the user's
// wallpaper, and this app's palette is the thing that makes it feel like a quiet evening
// rather than a system settings page. That decision is written in the direction.
package com.animeshdali.appbudget.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

// The dark scheme, which is the app's real appearance.
private val DarkScheme = darkColorScheme(
    primary = Terracotta,
    onPrimary = OnTerracotta,
    primaryContainer = TerracottaDim,
    onPrimaryContainer = Cream,

    secondary = Terracotta,
    onSecondary = OnTerracotta,
    secondaryContainer = TerracottaDim,
    onSecondaryContainer = Cream,

    tertiary = Terracotta,
    onTertiary = Cream,

    background = Ink1,
    onBackground = Cream,

    surface = Ink1,
    onSurface = Cream,
    surfaceVariant = Ink3,
    onSurfaceVariant = Stone,

    surfaceContainerLowest = Ink0,
    surfaceContainerLow = Ink2,
    surfaceContainer = Ink2,
    surfaceContainerHigh = Ink3,
    surfaceContainerHighest = Ink4,

    outline = StoneDim,
    outlineVariant = Ink5,

    error = Rust,
    onError = OnRust,
)

// The light scheme, so the app is not broken for anyone whose phone runs light.
private val LightScheme = lightColorScheme(
    primary = TerracottaDeep,
    onPrimary = Cream,
    primaryContainer = TerracottaPale,
    onPrimaryContainer = TerracottaDeep,

    secondary = TerracottaDeep,
    onSecondary = OnTerracotta,
    secondaryContainer = TerracottaPale,
    onSecondaryContainer = InkText,

    tertiary = TerracottaDeep,
    onTertiary = Cream,

    background = Paper1,
    onBackground = InkText,

    surface = Paper1,
    onSurface = InkText,
    surfaceVariant = Paper4,
    onSurfaceVariant = InkTextDim,

    surfaceContainerLowest = Paper0,
    surfaceContainerLow = Paper2,
    surfaceContainer = Paper3,
    surfaceContainerHigh = Paper4,
    surfaceContainerHighest = Paper5,

    outline = InkTextMuted,
    outlineVariant = Paper5,

    error = RustDeep,
    onError = Cream,
)

// Function that wraps content in the app's theme.
// Variables:
// darkTheme says which scheme to use; it follows the system by default.
// content is what to draw.
@Composable
fun AppBudgetTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
