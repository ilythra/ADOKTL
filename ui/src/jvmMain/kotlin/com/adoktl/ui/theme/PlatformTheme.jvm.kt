package com.adoktl.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font

private val SuitWeightSpecs = listOf(
    "fonts/suit_regular.ttf" to FontWeight.Normal,
    "fonts/suit_medium.ttf" to FontWeight.Medium,
    "fonts/suit_semibold.ttf" to FontWeight.SemiBold,
    "fonts/suit_bold.ttf" to FontWeight.Bold
)

private val cachedSuitFontFamily: FontFamily by lazy {
    val loader = ThemePreset::class.java.classLoader
    val loaded = SuitWeightSpecs.mapNotNull { (path, weight) ->
        loader?.getResourceAsStream(path)?.use { stream ->
            Font(identity = path, data = stream.readBytes(), weight = weight)
        }
    }
    if (loaded.size == SuitWeightSpecs.size) FontFamily(loaded) else FontFamily.Default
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
