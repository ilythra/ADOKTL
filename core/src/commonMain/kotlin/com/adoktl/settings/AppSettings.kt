package com.adoktl.settings

import kotlinx.serialization.Serializable

@Serializable
data class AppSettings(
    val language: String = "auto",
    val colorMode: String = "dark",
    val dynamicColor: Boolean = true,
    val themePreset: String = "ocean",
    val amoledDark: Boolean = false,
    val renderer: String = "auto",
    val renderMethod: String = "sync",
    val showTrail: Boolean = true,
    val trailSampleMode: String = "bpm",
    val targetFramerate: String = "auto",
    val loadMethod: String = "async",
    val hitsoundEnabled: Boolean = true,
    val showStats: Boolean = false,
    val useOGGCompression: Boolean = false
) {
    companion object {
        val DEFAULT = AppSettings()
    }
}
