package com.adoktl.platform.desktop.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import com.adoktl.ui.ADOKTLApp
import com.adoktl.ui.FilePickResult
import com.adoktl.ui.GameControls
import com.adoktl.ui.WelcomeScreen
import com.adoktl.ui.ZipArchiveSelection
import com.adoktl.ui.ZipLevelChoice
import com.adoktl.ui.ZipLevelSelectDialog
import com.adoktl.ui.i18n.EnStrings
import com.adoktl.ui.i18n.LocalStrings
import com.adoktl.ui.i18n.ZhCnStrings
import com.adoktl.ui.theme.ADOKTLTheme
import kotlin.test.Test
import kotlin.test.assertNotNull

class WelcomeScreenRenderTest {

    @Test
    fun rendersWelcomeScreenWithNonEmptyRecentFilesAndReturnTransition() {
        for (strings in listOf(EnStrings, ZhCnStrings)) {
            val scene = ImageComposeScene(width = 1024, height = 720) {
                CompositionLocalProvider(LocalStrings provides strings) {
                    ADOKTLTheme(darkTheme = true) {
                        WelcomeScreen(
                            onOpenLevel = {},
                            onOpenSettings = {},
                            onRecentLevel = {},
                            recentFiles = listOf(
                                "I:/charts/Demo/level.adofai",
                                "I:/charts/Another/chart.adofai"
                            )
                        )
                    }
                }
            }
            try {
                assertNotNull(scene.render(nanoTime = 1_000_000L))
            } finally {
                scene.close()
            }
        }

        // Simulate Game -> Back -> Welcome (now with recentResults populated)
        var triggerPick: ((FilePickResult) -> Unit)? = null
        var gameControlsRef: GameControls? = null
        val appScene = ImageComposeScene(width = 1024, height = 720) {
            ADOKTLApp(
                onPickLevel = { onResult -> triggerPick = onResult },
                gameViewFactory = { _, _, _, _, controls ->
                    gameControlsRef = controls
                }
            )
        }
        try {
            appScene.render(nanoTime = 1_000_000L)
            // Simulate picking a level -> moves to Screen.Game
            val onPick = triggerPick
            if (onPick != null) {
                onPick(FilePickResult(json = "{}", title = "level.adofai", filePath = "I:/charts/level.adofai"))
                appScene.render(nanoTime = 16_000_000L)
                gameControlsRef?.onBack?.invoke()
                assertNotNull(appScene.render(nanoTime = 33_000_000L))
            }
        } finally {
            appScene.close()
        }

        // Verify MD3 ZipLevelSelectDialog renders cleanly in both EN and ZH-CN
        for (strings in listOf(EnStrings, ZhCnStrings)) {
            val zipScene = ImageComposeScene(width = 1024, height = 720) {
                CompositionLocalProvider(LocalStrings provides strings) {
                    ADOKTLTheme(darkTheme = true) {
                        ZipLevelSelectDialog(
                            selection = ZipArchiveSelection(
                                filePath = "I:/charts/pack.zip",
                                archiveName = "pack.zip",
                                entries = listOf(
                                    ZipLevelChoice("level.adofai", 128_400L),
                                    ZipLevelChoice("alt/easy.adofai", 2_450_000L)
                                )
                            ),
                            onSelect = {},
                            onCancel = {}
                        )
                    }
                }
            }
            try {
                assertNotNull(zipScene.render(nanoTime = 1_000_000L))
            } finally {
                zipScene.close()
            }
        }
    }
}
