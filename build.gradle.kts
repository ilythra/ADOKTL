plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.compose.compiler) apply false
}

group = "com.adoktl"
version = (findProperty("adoktl.version") as String?)
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
    ?: System.getenv("ADOKTL_VERSION_TAG")?.trim()?.takeIf { it.isNotEmpty() }
    ?: error("Missing adoktl.version in gradle.properties")