import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

kotlin {
    androidTarget { compilations.all { kotlinOptions.jvmTarget = "17" } }

    sourceSets {
        val androidMain by getting {
            dependencies {
                implementation(project(":core"))
                implementation(project(":render"))
                implementation(project(":ui"))
                implementation(libs.androidx.activity.compose)
                implementation(libs.androidx.core.ktx)
                implementation(libs.kotlin.coroutines.android)
                implementation(libs.compose.material3)
                implementation(libs.compose.material.icons)
                implementation(libs.compose.ui)
                implementation(libs.compose.foundation)
                implementation(libs.tukaani.xz)
            }
        }
    }
}

android {
    namespace = "com.adoktl.android"
    compileSdk = 35

    val envVersionName = (System.getenv("ADOKTL_VERSION_NAME")
        ?: (project.findProperty("adoktl.versionName") as String?))
        ?.trim()
        ?.removePrefix("v")
        ?.takeIf { it.isNotBlank() }
        ?: "1.0.0"
    val envVersionCode = (System.getenv("ADOKTL_VERSION_CODE")
        ?: (project.findProperty("adoktl.versionCode") as String?))
        ?.toIntOrNull()
        ?.coerceAtLeast(1)
        ?: 1

    val keystorePath = (System.getenv("ANDROID_KEYSTORE_PATH")
        ?: (project.findProperty("ANDROID_KEYSTORE_PATH") as String?))
        ?.takeIf { it.isNotBlank() }
    val keystorePassword = (System.getenv("ANDROID_KEYSTORE_PASSWORD")
        ?: (project.findProperty("ANDROID_KEYSTORE_PASSWORD") as String?))
        ?.takeIf { it.isNotBlank() }
    val keyAliasName = (System.getenv("ANDROID_KEY_ALIAS")
        ?: (project.findProperty("ANDROID_KEY_ALIAS") as String?))
        ?.takeIf { it.isNotBlank() }
    val keyPasswordValue = (System.getenv("ANDROID_KEY_PASSWORD")
        ?: (project.findProperty("ANDROID_KEY_PASSWORD") as String?))
        ?.takeIf { it.isNotBlank() }

    val hasReleaseSigning = keystorePath != null &&
        file(keystorePath).isFile &&
        keystorePassword != null &&
        keyAliasName != null &&
        keyPasswordValue != null

    defaultConfig {
        applicationId = "com.adoktl.android"
        minSdk = 26
        targetSdk = 35
        versionCode = envVersionCode
        versionName = envVersionName
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(keystorePath!!)
                storePassword = keystorePassword
                keyAlias = keyAliasName
                keyPassword = keyPasswordValue
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    sourceSets {
        getByName("main") {
            assets.srcDirs("../../desktop/src/jvmMain/resources")
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

tasks.register<Copy>("packageReleaseXapk") {
    group = "build"
    description = "Packages release APK as xapk (sideload format)"

    dependsOn("assembleRelease")

    val appVersionName = android.defaultConfig.versionName ?: "1.0.0"
    val appVersionCode = android.defaultConfig.versionCode ?: 1
    val buildDir = layout.buildDirectory.get().asFile
    val releaseApkDir = file("${buildDir}/outputs/apk/release")
    val outDir = file("${buildDir}/outputs/xapk")

    outputs.dir(outDir)

    from(outDir) { exclude("*.apk", "*.xapk", "manifest.json") }

    from(releaseApkDir) {
        include("*.apk")
        exclude("*-unsigned.apk")
        rename { "app.apk" }
    }

    doFirst {
        val manifest = """
            {
              "app_name": "ADOKTL",
              "package_name": "com.adoktl.android",
              "version_name": "${appVersionName}",
              "version_code": ${appVersionCode},
              "min_sdk_version": 26,
              "target_sdk_version": 35,
              "split_config": [],
              "expansion": []
            }
        """.trimIndent()
        outDir.mkdirs()
        file("$outDir/manifest.json").writeText(manifest)
    }

    doLast {
        val apkFile = releaseApkDir.listFiles()
            ?.firstOrNull { it.extension == "apk" && !it.name.endsWith("-unsigned.apk") }
            ?: releaseApkDir.listFiles()?.firstOrNull { it.extension == "apk" }
            ?: error("No release APK found in $releaseApkDir")
        val xapkFile = file("${outDir}/${project.name}-${appVersionName}.xapk")
        val manifestBytes = file("${outDir}/manifest.json").readBytes()
        val apkBytes = apkFile.readBytes()

        ZipOutputStream(FileOutputStream(xapkFile)).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(manifestBytes)
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("app.apk"))
            zos.write(apkBytes)
            zos.closeEntry()
        }

        file("${outDir}/manifest.json").delete()
        println("XAPK written to: $xapkFile")
    }
}

tasks.register<Zip>("packageDebugApks") {
    group = "build"
    description = "Packages all debug APKs into apks archive (multi-ABI)"

    dependsOn("assembleDebug")

    val appVersionName = "1.0.0"

    archiveFileName.set("${project.name}-${appVersionName}-debug.apks")
    destinationDirectory.set(layout.buildDirectory.dir("outputs/apks"))

    from(layout.buildDirectory.dir("outputs/apk/debug")) {
        include("**/*.apk")
    }
}