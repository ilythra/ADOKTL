package com.adoktl.platform.desktop.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.adoktl.settings.AppSettings
import com.adoktl.ui.GameControls
import com.adoktl.ui.GameScreen
import com.adoktl.ui.LevelLoadState
import com.adoktl.ui.LevelLoadingDialog
import com.adoktl.ui.WelcomeScreen
import com.adoktl.ui.components.ExpressiveMorphShape
import com.adoktl.ui.components.ExpressiveShapeKind
import com.adoktl.ui.i18n.EnStrings
import com.adoktl.ui.i18n.LocalStrings
import com.adoktl.ui.i18n.ZhCnStrings
import com.adoktl.ui.screens.ResourceSetupScreen
import com.adoktl.ui.screens.SettingsPage
import com.adoktl.ui.screens.SettingsScreen
import com.adoktl.ui.theme.ADOKTLTheme
import com.adoktl.ui.theme.ThemePreset
import com.adoktl.ui.theme.presetColorScheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MaterialYouScreensRenderTest {

    @Test
    fun expressiveMorphShapeProducesBoundedGenericOutlinesAcrossAllSteps() {
        val size = Size(120f, 120f)
        val density = Density(1f)
        val kinds = ExpressiveShapeKind.entries
        for (idx in kinds.indices) {
            for (offset in listOf(0f, 0.35f, 0.5f, 0.85f)) {
                val outline = ExpressiveMorphShape(idx + offset).createOutline(
                    size = size,
                    layoutDirection = LayoutDirection.Ltr,
                    density = density
                )
                assertTrue(outline is Outline.Generic, "Expected Generic path outline for $idx+$offset")
                val bounds = outline.bounds
                assertFalse(bounds.isEmpty, "Shape bounds should not be empty")
                assertTrue(bounds.left >= 0f && bounds.top >= 0f, "Bounds clipped negative: $bounds")
                assertTrue(bounds.right <= size.width && bounds.bottom <= size.height, "Bounds overflow: $bounds")
            }
        }
    }

    @Test
    fun allThemePresetsHaveDistinctDarkCardVsSurfaceAndCompleteTokens() {
        for (preset in ThemePreset.entries) {
            val light = presetColorScheme(preset, darkTheme = false)
            val dark = presetColorScheme(preset, darkTheme = true)
            assertTrue(light.surfaceBright != dark.surfaceBright)
            assertTrue(dark.surfaceContainerHigh != dark.surface)
            assertTrue(dark.surfaceBright != dark.surfaceContainer)
            assertEquals(ThemePreset.fromId(preset.id), preset)
        }
    }

    @Test
    fun rendersAllMaterialYouScreensAcrossModesAndPresets() {
        val configs = listOf(
            Triple("light", "ocean", false),
            Triple("dark", "sakura", false),
            Triple("dark", "forest", true)
        )
        for ((mode, preset, amoled) in configs) {
            val settings = AppSettings(
                language = "zh-CN",
                colorMode = mode,
                dynamicColor = false,
                themePreset = preset,
                amoledDark = amoled
            )
            val strings = if (mode == "light") EnStrings else ZhCnStrings

            fun renderCheck(width: Int = 440, height: Int = 860, block: @androidx.compose.runtime.Composable () -> Unit) {
                val scene = ImageComposeScene(width = width, height = height) {
                    CompositionLocalProvider(LocalStrings provides strings) {
                        ADOKTLTheme(
                            colorMode = mode,
                            dynamicColor = false,
                            themePreset = preset,
                            amoledDark = amoled
                        ) {
                            block()
                        }
                    }
                }
                try {
                    assertNotNull(scene.render(nanoTime = 16_000_000L))
                } finally {
                    scene.close()
                }
            }

            val sampleRecents = listOf(
                "I:/Charts/Song/level.adofai",
                "I:/Charts/Pack.zip!/main/level.adofai",
                "I:/Charts/Chart.ilytx"
            )
            for ((w, h) in listOf(440 to 860, 1280 to 800)) {
                renderCheck(w, h) {
                    WelcomeScreen(
                        onOpenLevel = {},
                        onOpenSettings = {},
                        onRecentLevel = {},
                        recentFiles = sampleRecents
                    )
                }
                for (page in SettingsPage.entries) {
                    renderCheck(w, h) {
                        SettingsScreen(
                            settings = settings,
                            onUpdateSettings = {},
                            onRequestImportResource = {},
                            onBack = {},
                            initialPage = page
                        )
                    }
                }
            }
            renderCheck {
                WelcomeScreen(
                    onOpenLevel = {},
                    onOpenSettings = {},
                    onRecentLevel = {},
                    recentFiles = emptyList()
                )
            }
            renderCheck {
                ResourceSetupScreen(
                    languageSetting = "auto",
                    onLanguageChange = {},
                    onRequestImportResource = {}
                )
            }
            renderCheck {
                LevelLoadingDialog(
                    state = LevelLoadState(
                        visible = true,
                        progress = 0.62f,
                        stage = "Decoding textures",
                        detail = "background.png"
                    )
                )
            }
            renderCheck {
                GameScreen(
                    levelPath = "I:/Levels/Test/level.adofai",
                    onBack = {},
                    controls = GameControls()
                ) {}
            }
        }
    }

    @Test
    fun desktopWindowIconLoadsFromClasspathAtExpectedResolution() {
        val bytes = Thread.currentThread().contextClassLoader
            ?.getResourceAsStream("icon/adoktl_icon.png")
            ?.use { it.readBytes() }
        assertNotNull(bytes, "Expected icon/adoktl_icon.png on desktop runtime classpath")
        val bmp = org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap()
        assertEquals(256, bmp.width)
        assertEquals(256, bmp.height)
    }
}
