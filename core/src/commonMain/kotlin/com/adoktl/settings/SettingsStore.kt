package com.adoktl.settings

import kotlinx.serialization.json.Json

object AppSettingsCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun encode(settings: AppSettings): String =
        json.encodeToString(AppSettings.serializer(), settings)

    fun decodeOrDefault(raw: String?): AppSettings {
        if (raw.isNullOrBlank()) return AppSettings.DEFAULT
        return runCatching { json.decodeFromString(AppSettings.serializer(), raw) }
            .getOrDefault(AppSettings.DEFAULT)
    }
}

expect object SettingsStore {
    fun load(): AppSettings
    fun save(settings: AppSettings)
}
