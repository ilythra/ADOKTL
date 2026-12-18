package com.adoktl.settings

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsStoreTest {

    @Test
    fun roundTripsAndHandlesMissingOrCorruptSettings() {
        val dir = Files.createTempDirectory("adoktl-settings-test-").toFile()
        try {
            val file = File(dir, "settings.json")
            SettingsStore.configureFile(file)

            assertEquals(AppSettings.DEFAULT, SettingsStore.load())

            val custom = AppSettings(
                language = "zh-CN",
                colorMode = "light",
                dynamicColor = false,
                themePreset = "sakura",
                amoledDark = true,
                renderer = "opengl",
                renderMethod = "async",
                showTrail = false,
                trailSampleMode = "fixed",
                targetFramerate = "144",
                loadMethod = "sync",
                hitsoundEnabled = false,
                showStats = true,
                useOGGCompression = true
            )
            SettingsStore.save(custom)
            assertEquals(custom, SettingsStore.load())

            file.writeText("{not valid json")
            assertEquals(AppSettings.DEFAULT, SettingsStore.load())
        } finally {
            dir.deleteRecursively()
        }
    }
}
