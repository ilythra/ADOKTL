package com.adoktl.settings

import android.content.Context
import java.io.File

actual object SettingsStore {
    private val lock = Any()

    @Volatile
    private var appContext: Context? = null

    fun configure(context: Context) {
        synchronized(lock) {
            appContext = context.applicationContext
        }
    }

    private fun settingsFile(): File? {
        val ctx = appContext ?: return null
        return File(ctx.filesDir, "adoktl_settings.json")
    }

    actual fun load(): AppSettings = synchronized(lock) {
        val file = settingsFile() ?: return AppSettings.DEFAULT
        if (!file.isFile) return AppSettings.DEFAULT
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
        return AppSettingsCodec.decodeOrDefault(raw)
    }

    actual fun save(settings: AppSettings) {
        synchronized(lock) {
            runCatching {
                val file = settingsFile() ?: return
                file.parentFile?.mkdirs()
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(AppSettingsCodec.encode(settings), Charsets.UTF_8)
                if (!tmp.renameTo(file)) {
                    tmp.copyTo(file, overwrite = true)
                    tmp.delete()
                }
            }
        }
    }
}
