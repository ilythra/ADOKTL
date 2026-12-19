package com.adoktl.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import org.jetbrains.skia.Image

private const val SuitRegularFontPath = "fonts/suit_regular.ttf"
private const val AppIconResourcePath = "icon/adoktl_icon.png"

private val cachedSuitFontFamily: FontFamily by lazy {
    val loader = ThemePreset::class.java.classLoader
    val font = loader?.getResourceAsStream(SuitRegularFontPath)?.use { stream ->
        Font(identity = SuitRegularFontPath, data = stream.readBytes(), weight = FontWeight.Normal)
    }
    if (font != null) FontFamily(font) else FontFamily.Default
}

private val cachedAppIconPainter: Painter? by lazy {
    runCatching {
        val bytes = ThemePreset::class.java.classLoader
            ?.getResourceAsStream(AppIconResourcePath)
            ?.use { it.readBytes() }
        bytes?.let { BitmapPainter(Image.makeFromEncoded(it).toComposeImageBitmap()) }
    }.getOrNull()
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
actual fun rememberAppIconPainter(): Painter? = cachedAppIconPainter

@Composable
actual fun SyncPlatformSystemBars(darkTheme: Boolean) {}

actual fun supportsDynamicColor(): Boolean = false

actual fun supportsDirectX(): Boolean =
    System.getProperty("os.name", "").lowercase().contains("win")
