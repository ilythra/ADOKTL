plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.library)
}

val rawVersionInput = (project.findProperty("adoktl.version") as String?)
    ?: System.getenv("ADOKTL_VERSION_TAG")
    ?: rootProject.version.toString()
val variantInput = (project.findProperty("adoktl.variant") as String?)
    ?: System.getenv("ADOKTL_VARIANT")
    ?: "full"

val parsedVersion = AdoktlPackaging.parseVersion(rawVersionInput, variantInput)
val generatedVersionDir = layout.buildDirectory.dir("generated/adoktlVersion/kotlin")

val generateBuildVersion by tasks.registering {
    val outDir = generatedVersionDir
    inputs.property("coreVersion", parsedVersion.coreVersion)
    inputs.property("channel", parsedVersion.channel)
    inputs.property("preNumber", parsedVersion.preNumber ?: -1)
    inputs.property("rawTag", parsedVersion.rawTag)
    inputs.property("variant", parsedVersion.variant)
    outputs.dir(outDir)
    doLast {
        AdoktlPackaging.generateBuildVersionKt(parsedVersion, outDir.get().asFile)
    }
}

val resourcePackOutputFile = layout.buildDirectory.file("resourcePack/adoktl-resources.adoktl.xz")

val buildResourcePack by tasks.registering {
    val assetsDir = rootProject.file("shared-assets")
    val fullI18nDir = rootProject.file("shared-i18n/full")
    val outFile = resourcePackOutputFile
    inputs.dir(assetsDir)
    inputs.dir(fullI18nDir)
    inputs.property("rawTag", parsedVersion.rawTag)
    outputs.file(outFile)
    doLast {
        AdoktlPackaging.buildAdoktlResourcePack(
            sharedAssetsDir = assetsDir,
            fullI18nDir = fullI18nDir,
            versionTag = parsedVersion.rawTag,
            outFile = outFile.get().asFile
        )
    }
}

kotlin {
    jvm { compilations.all { kotlinOptions.jvmTarget = "17" } }
    androidTarget { compilations.all { kotlinOptions.jvmTarget = "17" } }
    linuxX64()
    mingwX64()

    sourceSets {
        val commonMain by getting {
            kotlin.srcDir(generatedVersionDir)
            dependencies {
                implementation(libs.kotlin.coroutines.core)
                implementation(libs.kotlin.serialization.json)
            }
        }
        val commonTest by getting {
            dependencies {
                implementation(kotlin("test"))
            }
        }
        val jvmAndAndroidMain by creating {
            dependsOn(commonMain)
        }
        val androidMain by getting {
            dependsOn(jvmAndAndroidMain)
            dependencies {
                implementation(libs.tukaani.xz)
            }
        }
        val jvmMain by getting {
            dependsOn(jvmAndAndroidMain)
            dependencies {
                implementation(libs.tukaani.xz)
            }
        }
        val linuxX64Main by getting
        val mingwX64Main by getting
    }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask<*>>().configureEach {
    dependsOn(generateBuildVersion)
}

android {
    namespace = "com.adoktl.core"
    compileSdk = 35
    defaultConfig {
        minSdk = 26
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

group = "com.adoktl"
version = parsedVersion.coreVersion
