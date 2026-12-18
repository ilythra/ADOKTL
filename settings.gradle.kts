pluginManagement {
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
        gradlePluginPortal()
        google()
    }
}

dependencyResolutionManagement {
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
        google()
    }
}

rootProject.name = "ADOKTL"

include(":core")
include(":render")
include(":ui")
include(":platform:desktop")
include(":platform:android:app")
include(":platform:android:assetpack")
