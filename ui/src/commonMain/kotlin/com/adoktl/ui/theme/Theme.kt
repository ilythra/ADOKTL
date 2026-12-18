package com.adoktl.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val LocalDarkMode = compositionLocalOf { true }

val ADOKTLShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

object AdoktlColors {
    val pageContainerColor: Color
        @Composable get() = if (LocalDarkMode.current) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }

    val cardItemColor: Color
        @Composable get() = if (LocalDarkMode.current) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceBright
        }

    val unselectedControlContainerColor: Color
        @Composable get() = if (LocalDarkMode.current) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }

    @OptIn(ExperimentalMaterial3Api::class)
    val topBarColors: TopAppBarColors
        @Composable get() = if (LocalDarkMode.current) {
            TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
            )
        } else {
            TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
            )
        }
}

@Composable
private fun animColor(target: Color): Color {
    val animated by animateColorAsState(
        targetValue = target,
        animationSpec = AdoktlMotion.defaultEffectsSpec()
    )
    return animated
}

@Composable
private fun animateColorSchemeAsState(target: ColorScheme): ColorScheme = target.copy(
    primary = animColor(target.primary),
    onPrimary = animColor(target.onPrimary),
    primaryContainer = animColor(target.primaryContainer),
    onPrimaryContainer = animColor(target.onPrimaryContainer),
    inversePrimary = animColor(target.inversePrimary),
    secondary = animColor(target.secondary),
    onSecondary = animColor(target.onSecondary),
    secondaryContainer = animColor(target.secondaryContainer),
    onSecondaryContainer = animColor(target.onSecondaryContainer),
    tertiary = animColor(target.tertiary),
    onTertiary = animColor(target.onTertiary),
    tertiaryContainer = animColor(target.tertiaryContainer),
    onTertiaryContainer = animColor(target.onTertiaryContainer),
    background = animColor(target.background),
    onBackground = animColor(target.onBackground),
    surface = animColor(target.surface),
    onSurface = animColor(target.onSurface),
    surfaceVariant = animColor(target.surfaceVariant),
    onSurfaceVariant = animColor(target.onSurfaceVariant),
    surfaceTint = animColor(target.surfaceTint),
    inverseSurface = animColor(target.inverseSurface),
    inverseOnSurface = animColor(target.inverseOnSurface),
    error = animColor(target.error),
    onError = animColor(target.onError),
    errorContainer = animColor(target.errorContainer),
    onErrorContainer = animColor(target.onErrorContainer),
    outline = animColor(target.outline),
    outlineVariant = animColor(target.outlineVariant),
    scrim = animColor(target.scrim),
    surfaceBright = animColor(target.surfaceBright),
    surfaceDim = animColor(target.surfaceDim),
    surfaceContainer = animColor(target.surfaceContainer),
    surfaceContainerHigh = animColor(target.surfaceContainerHigh),
    surfaceContainerHighest = animColor(target.surfaceContainerHighest),
    surfaceContainerLow = animColor(target.surfaceContainerLow),
    surfaceContainerLowest = animColor(target.surfaceContainerLowest)
)

@Composable
fun ADOKTLTheme(
    darkTheme: Boolean = true,
    colorMode: String = if (darkTheme) "dark" else "light",
    dynamicColor: Boolean = true,
    themePreset: String = "ocean",
    amoledDark: Boolean = false,
    content: @Composable () -> Unit
) {
    val resolvedDark = when (colorMode.lowercase()) {
        "system" -> isSystemInDarkTheme()
        "light" -> false
        else -> true
    }
    val preset = remember(themePreset) { ThemePreset.fromId(themePreset) }
    val baseScheme = rememberPlatformColorScheme(resolvedDark, dynamicColor, preset)
    val targetScheme = remember(resolvedDark, amoledDark, baseScheme) {
        if (resolvedDark && amoledDark) {
            baseScheme.copy(
                background = Color.Black,
                surface = Color.Black
            )
        } else {
            baseScheme
        }
    }
    val animatedScheme = animateColorSchemeAsState(targetScheme)
    val fontFamily = rememberPlatformFontFamily()
    val typography = remember(fontFamily) { adoktlTypography(fontFamily) }

    SyncPlatformSystemBars(resolvedDark)

    CompositionLocalProvider(LocalDarkMode provides resolvedDark) {
        MaterialTheme(
            colorScheme = animatedScheme,
            shapes = ADOKTLShapes,
            typography = typography,
            content = content
        )
    }
}
