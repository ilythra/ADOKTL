package com.adoktl.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontFamily

@Composable
expect fun rememberPlatformColorScheme(
    darkTheme: Boolean,
    dynamicColor: Boolean,
    preset: ThemePreset
): ColorScheme

@Composable
expect fun rememberPlatformFontFamily(): FontFamily

@Composable
expect fun rememberAppIconPainter(): Painter?

@Composable
expect fun SyncPlatformSystemBars(darkTheme: Boolean)

expect fun supportsDynamicColor(): Boolean

expect fun supportsDirectX(): Boolean

expect fun supportsVulkan(): Boolean
