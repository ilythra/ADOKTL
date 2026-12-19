plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

val rawVersionInput = (project.findProperty("adoktl.version") as String?)
    ?: System.getenv("ADOKTL_VERSION_TAG")
    ?: rootProject.version.toString()
val variantInput = (project.findProperty("adoktl.variant") as String?)
    ?: System.getenv("ADOKTL_VARIANT")
    ?: "full"
val useAssetPack = ((project.findProperty("adoktl.androidAssetPack") as String?)
    ?: System.getenv("ADOKTL_ANDROID_ASSET_PACK"))
    .equals("true", ignoreCase = true)

val parsedVersion = AdoktlPackaging.parseVersion(rawVersionInput, variantInput)
val isFullVariant = parsedVersion.variant == "full"

val generatedSharedResDir = layout.buildDirectory.dir("generated/adoktlSharedRes")
val generatedBundledAssetsDir = layout.buildDirectory.dir("generated/adoktlBundledAssets")

val syncAndroidI18nRes by tasks.registering {
    val bootstrapDir = rootProject.file("shared-i18n/bootstrap")
    val fullDir = if (isFullVariant) rootProject.file("shared-i18n/full") else null
    val outDir = generatedSharedResDir
    inputs.dir(bootstrapDir)
    if (fullDir != null) inputs.dir(fullDir)
    inputs.property("isFull", isFullVariant)
    outputs.dir(outDir)
    doLast {
        AdoktlPackaging.syncAndroidStringsRes(bootstrapDir, fullDir, outDir.get().asFile)
    }
}

val syncBundledAssets by tasks.registering {
    val assetsDir = rootProject.file("shared-assets")
    val fullI18nDir = rootProject.file("shared-i18n/full")
    val outDir = generatedBundledAssetsDir
    val rawTag = parsedVersion.rawTag
    val shouldBundle = isFullVariant && !useAssetPack
    inputs.dir(assetsDir)
    inputs.dir(fullI18nDir)
    inputs.property("shouldBundle", shouldBundle)
    inputs.property("rawTag", rawTag)
    outputs.dir(outDir)
    doLast {
        val dir = outDir.get().asFile
        if (shouldBundle) {
            AdoktlPackaging.syncUnpackedResources(assetsDir, fullI18nDir, rawTag, dir)
        } else {
            if (dir.exists()) dir.deleteRecursively()
            dir.mkdirs()
        }
    }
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
        versionName = parsedVersion.displayVersion
        resourceConfigurations += listOf("en", "zh-rCN")
    }

    if (useAssetPack) {
        assetPacks += listOf(":platform:android:assetpack")
    }

    bundle {
        abi { enableSplit = true }
        language { enableSplit = true }
        density { enableSplit = false }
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
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
            res.srcDir(syncAndroidI18nRes.map { generatedSharedResDir.get() })
            assets.srcDir(syncBundledAssets.map { generatedBundledAssetsDir.get() })
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

tasks.configureEach {
    if (name == "preBuild" ||
        (name.startsWith("map") && name.endsWith("SourceSetPaths")) ||
        (name.startsWith("generate") && name.endsWith("Resources")) ||
        (name.startsWith("merge") && (name.endsWith("Resources") || name.endsWith("Assets"))) ||
        (name.startsWith("package") && (name.endsWith("Resources") || name.endsWith("Assets"))) ||
        (name.startsWith("parse") && name.endsWith("LocalResources"))
    ) {
        dependsOn(syncAndroidI18nRes, syncBundledAssets)
    }
}
