package com.adoktl.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

@Composable
actual fun rememberPlatformColorScheme(
    darkTheme: Boolean,
    dynamicColor: Boolean,
    preset: ThemePreset
): ColorScheme = presetColorScheme(preset, darkTheme)

@Composable
actual fun SyncPlatformSystemBars(darkTheme: Boolean) {}

actual fun supportsDynamicColor(): Boolean = false
