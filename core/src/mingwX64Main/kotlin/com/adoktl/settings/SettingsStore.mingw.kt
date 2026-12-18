package com.adoktl.settings

actual object SettingsStore {
    private var inMemory: AppSettings = AppSettings.DEFAULT
    actual fun load(): AppSettings = inMemory
    actual fun save(settings: AppSettings) {
        inMemory = settings
    }
}
