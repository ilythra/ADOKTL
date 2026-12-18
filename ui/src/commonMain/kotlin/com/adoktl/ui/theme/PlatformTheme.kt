package com.adoktl.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

@Composable
expect fun rememberPlatformColorScheme(
    darkTheme: Boolean,
    dynamicColor: Boolean,
    preset: ThemePreset
): ColorScheme

@Composable
expect fun SyncPlatformSystemBars(darkTheme: Boolean)

expect fun supportsDynamicColor(): Boolean
