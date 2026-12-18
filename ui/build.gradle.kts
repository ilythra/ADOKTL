plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.android.library)
}

val generatedBootstrapI18nDir = layout.buildDirectory.dir("generated/adoktlBootstrapI18n/kotlin")

val generateBootstrapStrings by tasks.registering {
    val bootstrapDir = rootProject.file("shared-i18n/bootstrap")
    val outDir = generatedBootstrapI18nDir
    inputs.dir(bootstrapDir)
    outputs.dir(outDir)
    doLast {
        AdoktlPackaging.generateBootstrapStringsKt(bootstrapDir, outDir.get().asFile)
    }
}

kotlin {
    jvm { compilations.all { kotlinOptions.jvmTarget = "17" } }
    androidTarget { compilations.all { kotlinOptions.jvmTarget = "17" } }

    sourceSets {
        val commonMain by getting {
            kotlin.srcDir(generatedBootstrapI18nDir)
            dependencies {
                implementation(project(":core"))
                implementation(project(":render"))
                implementation(libs.kotlin.coroutines.core)
                implementation(libs.compose.material3)
                implementation(libs.compose.ui)
                implementation(libs.compose.foundation)
            }
        }
        val commonTest by getting {
            dependencies {
                implementation(kotlin("test"))
            }
        }
        val androidMain by getting {
            dependencies {
                implementation(libs.androidx.core.ktx)
            }
        }
        val jvmMain by getting
    }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask<*>>().configureEach {
    dependsOn(generateBootstrapStrings)
}

tasks.withType<Test>().configureEach {
    systemProperty("adoktl.testAssetsDir", rootProject.file("shared-assets").absolutePath)
    systemProperty("adoktl.testI18nDir", rootProject.file("shared-i18n/full").absolutePath)
    systemProperty("adoktl.resourceRoot", layout.buildDirectory.dir("testResourceRoot").get().asFile.absolutePath)
}

android {
    namespace = "com.adoktl.ui"
    compileSdk = 35
    defaultConfig {
        minSdk = 26
    }
    sourceSets {
        getByName("main") {
            assets.srcDir("src/commonMain/resources")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

group = "com.adoktl"
version = project(":core").version
