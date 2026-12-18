package com.adoktl.settings

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

actual object SettingsStore {
    private val lock = Any()

    @Volatile
    private var customFile: File? = null

    fun configureFile(file: File) {
        synchronized(lock) {
            customFile = file
        }
    }

    private fun settingsFile(): File {
        customFile?.let { return it }
        System.getProperty("adoktl.settingsFile")?.takeIf { it.isNotBlank() }?.let {
            return File(it)
        }
        val os = System.getProperty("os.name")?.lowercase() ?: ""
        val userHome = System.getProperty("user.home") ?: "."
        val dir = when {
            os.contains("win") -> {
                val appData = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
                if (appData != null) File(appData, "ADOKTL") else File(userHome, ".adoktl")
            }
            os.contains("mac") -> File(userHome, "Library/Application Support/ADOKTL")
            else -> {
                val xdg = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }
                if (xdg != null) File(xdg, "adoktl") else File(userHome, ".config/adoktl")
            }
        }
        return File(dir, "settings.json")
    }

    actual fun load(): AppSettings = synchronized(lock) {
        val file = settingsFile()
        if (!file.isFile) return AppSettings.DEFAULT
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
        return AppSettingsCodec.decodeOrDefault(raw)
    }

    actual fun save(settings: AppSettings) {
        synchronized(lock) {
            runCatching {
                val file = settingsFile()
                file.parentFile?.mkdirs()
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(AppSettingsCodec.encode(settings), Charsets.UTF_8)
                try {
                    Files.move(
                        tmp.toPath(),
                        file.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE
                    )
                } catch (_: Throwable) {
                    Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
            }
        }
    }
}
