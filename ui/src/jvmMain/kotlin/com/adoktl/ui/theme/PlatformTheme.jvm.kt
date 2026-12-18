package com.adoktl.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font

private const val SuitRegularFontPath = "fonts/suit_regular.ttf"

private val cachedSuitFontFamily: FontFamily by lazy {
    val loader = ThemePreset::class.java.classLoader
    val font = loader?.getResourceAsStream(SuitRegularFontPath)?.use { stream ->
        Font(identity = SuitRegularFontPath, data = stream.readBytes(), weight = FontWeight.Normal)
    }
    if (font != null) FontFamily(font) else FontFamily.Default
}

@Composable
actual fun rememberPlatformColorScheme(
    darkTheme: Boolean,
    dynamicColor: Boolean,
    preset: ThemePreset
): ColorScheme = presetColorScheme(preset, darkTheme)

@Composable
actual fun rememberPlatformFontFamily(): FontFamily = cachedSuitFontFamily

@Composable
actual fun SyncPlatformSystemBars(darkTheme: Boolean) {}

actual fun supportsDynamicColor(): Boolean = false
