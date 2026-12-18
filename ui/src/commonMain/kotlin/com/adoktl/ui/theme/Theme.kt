package com.adoktl.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val LocalDarkMode = compositionLocalOf { true }

val ADOKTLShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

object AdoktlColors {
    val pageContainerColor: Color
        @Composable get() = if (LocalDarkMode.current) {
            MaterialTheme.colorScheme.background
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        }

    val cardItemColor: Color
        @Composable get() = if (LocalDarkMode.current) {
            MaterialTheme.colorScheme.surfaceContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        }

    @OptIn(ExperimentalMaterial3Api::class)
    val topBarColors: TopAppBarColors
        @Composable get() = TopAppBarDefaults.topAppBarColors(
            containerColor = pageContainerColor,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
}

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
    val finalScheme = remember(resolvedDark, amoledDark, baseScheme) {
        if (resolvedDark && amoledDark) {
            baseScheme.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color(0xFF0E1013),
                surfaceContainer = Color(0xFF15181C)
            )
        } else {
            baseScheme
        }
    }

    SyncPlatformSystemBars(resolvedDark)

    CompositionLocalProvider(LocalDarkMode provides resolvedDark) {
        MaterialTheme(
            colorScheme = finalScheme,
            shapes = ADOKTLShapes,
            content = content
        )
    }
}
