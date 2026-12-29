// The theme. Builds both schemes from Color.kt and applies the type and the shapes.
// Input  is the content to draw.
// Output is that content, inside MaterialTheme.
// Usage: wrap the whole app in DapheWatchTheme { ... }, in MainActivity and in any preview
//   or screenshot test, so every surface is drawn from one place.
//
// Dynamic colour is deliberately not offered. It takes the palette from the user's
// wallpaper, and this app's palette is taken from the bird that stands behind it. A page
// coloured from a wallpaper and a bird that is not would look like two apps.
package com.animeshdali.appbudget.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

// The dark scheme, which is the app's real appearance.
private val DarkScheme = darkColorScheme(
    primary = Ochre,
    onPrimary = OnOchre,
    primaryContainer = OchreDim,
    onPrimaryContainer = Chalk,

    secondary = Ochre,
    onSecondary = OnOchre,
    secondaryContainer = OchreDim,
    onSecondaryContainer = Chalk,

    tertiary = Ochre,
    onTertiary = OnOchre,

    background = Slate1,
    onBackground = Chalk,

    surface = Slate1,
    onSurface = Chalk,
    surfaceVariant = Slate3,
    onSurfaceVariant = Mist,

    surfaceContainerLowest = Slate0,
    surfaceContainerLow = Slate2,
    surfaceContainer = Slate2,
    surfaceContainerHigh = Slate3,
    surfaceContainerHighest = Slate4,

    outline = MistDim,
    outlineVariant = Slate5,

    error = Nape,
    onError = OnNape,
)

// The light scheme, so the app is not broken for anyone whose phone runs light.
private val LightScheme = lightColorScheme(
    primary = OchreDeep,
    onPrimary = Paper0,
    primaryContainer = OchrePale,
    onPrimaryContainer = OchreDeep,

    secondary = OchreDeep,
    onSecondary = Paper0,
    secondaryContainer = OchrePale,
    onSecondaryContainer = SlateText,

    tertiary = OchreDeep,
    onTertiary = Paper0,

    background = Paper1,
    onBackground = SlateText,

    surface = Paper1,
    onSurface = SlateText,
    surfaceVariant = Paper4,
    onSurfaceVariant = SlateTextDim,

    surfaceContainerLowest = Paper0,
    surfaceContainerLow = Paper2,
    surfaceContainer = Paper3,
    surfaceContainerHigh = Paper4,
    surfaceContainerHighest = Paper5,

    outline = SlateTextMuted,
    outlineVariant = Paper5,

    error = NapeDeep,
    onError = Paper0,
)

// Function that wraps content in the app's theme.
// Variables:
// darkTheme says which scheme to use; it follows the system by default.
// content is what to draw.
@Composable
fun DapheWatchTheme(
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
