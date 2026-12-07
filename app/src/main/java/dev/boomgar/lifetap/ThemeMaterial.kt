package dev.boomgar.lifetap

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver

internal val LocalTableTheme = staticCompositionLocalOf { LifeTapTheme.default }

/** Use the board's surfaces and accents for Material controls, including keyboard entry. */
@Composable
internal fun ThemeMaterial(theme: TableTheme, content: @Composable () -> Unit) {
    val colors =
        remember(theme) {
            val base = Color(theme.base)
            val ring = Color(theme.ring)
            val ink = Color(theme.ink)
            val accent = Color(theme.resultFill)
            val defaults = if (theme.light) lightColorScheme() else darkColorScheme()
            val scheme =
                defaults.copy(
                    primary = accent,
                    onPrimary = base,
                    primaryContainer = base,
                    onPrimaryContainer = accent,
                    secondary = ink,
                    onSecondary = base,
                    secondaryContainer = base,
                    onSecondaryContainer = ink,
                    background = base,
                    onBackground = ink,
                    surface = base,
                    onSurface = ink,
                    surfaceVariant = ring,
                    onSurfaceVariant = ink,
                    surfaceContainerHigh = ring,
                    surfaceTint = accent,
                    outline = ink.copy(alpha = .65f),
                    outlineVariant = ink.copy(alpha = .35f),
                    error = Color(theme.cancelInk),
                    onError = base,
                )
            if (theme.monochrome) scheme.withNeutralDefaults(theme) else scheme
        }
    CompositionLocalProvider(LocalTableTheme provides theme) {
        MaterialTheme(colorScheme = colors, content = content)
    }
}

/**
 * Material's stock dark scheme still has purple surfaces, fixed accents and red error fills.
 * Selection handles and highlights already follow the primary ink through MaterialTheme.
 */
private fun ColorScheme.withNeutralDefaults(theme: TableTheme): ColorScheme {
    val raised = Color(theme.flagFill)
    val muted = onSurface.copy(alpha = .75f).compositeOver(surface)
    return copy(
        inversePrimary = surface,
        inverseSurface = onSurface,
        inverseOnSurface = surface,
        tertiary = onSurface,
        onTertiary = surface,
        tertiaryContainer = raised,
        onTertiaryContainer = onSurface,
        errorContainer = raised,
        onErrorContainer = onSurface,
        surfaceBright = raised,
        surfaceDim = surface,
        surfaceContainerLowest = surface,
        surfaceContainerLow = surface,
        surfaceContainer = surfaceVariant,
        surfaceContainerHighest = raised,
        primaryFixed = onSurface,
        primaryFixedDim = muted,
        onPrimaryFixed = surface,
        onPrimaryFixedVariant = raised,
        secondaryFixed = onSurface,
        secondaryFixedDim = muted,
        onSecondaryFixed = surface,
        onSecondaryFixedVariant = raised,
        tertiaryFixed = onSurface,
        tertiaryFixedDim = muted,
        onTertiaryFixed = surface,
        onTertiaryFixedVariant = raised,
    )
}
