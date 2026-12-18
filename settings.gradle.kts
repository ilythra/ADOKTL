pluginManagement {
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        google()
        gradlePluginPortal()
        mavenCentral()
    }
}

rootProject.name = "ADOKTL"

include(":core")
include(":render")
include(":ui")
include(":platform:desktop")
include(":platform:android:app")
include(":platform:android:assetpack")
