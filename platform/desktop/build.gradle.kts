plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

kotlin {
    jvm()
    linuxX64()
    mingwX64()

    sourceSets {
        val commonMain by getting {
            dependencies {
                implementation(project(":core"))
                implementation(project(":render"))
                implementation(libs.kotlin.coroutines.core)
            }
        }

        val jvmMain by getting {
            dependencies {
                implementation(project(":ui"))
                implementation(libs.kotlin.coroutines.core)
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:${libs.versions.coroutines.get()}")
                implementation(libs.lwjgl.core)
                implementation(libs.lwjgl.glfw)
                implementation(libs.lwjgl.opengl)
                implementation(libs.lwjgl.stb)
                implementation(libs.lwjgl.awt)
                implementation(libs.lwjgl.nfd)
                implementation(libs.tukaani.xz)
                implementation("org.lwjgl:lwjgl:${libs.versions.lwjgl.get()}:natives-windows")
                implementation("org.lwjgl:lwjgl:${libs.versions.lwjgl.get()}:natives-linux")
                implementation("org.lwjgl:lwjgl:${libs.versions.lwjgl.get()}:natives-macos")
                implementation("org.lwjgl:lwjgl:${libs.versions.lwjgl.get()}:natives-macos-arm64")
                implementation("org.lwjgl:lwjgl-glfw:${libs.versions.lwjgl.get()}:natives-windows")
                implementation("org.lwjgl:lwjgl-glfw:${libs.versions.lwjgl.get()}:natives-linux")
                implementation("org.lwjgl:lwjgl-glfw:${libs.versions.lwjgl.get()}:natives-macos")
                implementation("org.lwjgl:lwjgl-glfw:${libs.versions.lwjgl.get()}:natives-macos-arm64")
                implementation("org.lwjgl:lwjgl-opengl:${libs.versions.lwjgl.get()}:natives-windows")
                implementation("org.lwjgl:lwjgl-opengl:${libs.versions.lwjgl.get()}:natives-linux")
                implementation("org.lwjgl:lwjgl-opengl:${libs.versions.lwjgl.get()}:natives-macos")
                implementation("org.lwjgl:lwjgl-opengl:${libs.versions.lwjgl.get()}:natives-macos-arm64")
                implementation("org.lwjgl:lwjgl-stb:${libs.versions.lwjgl.get()}:natives-windows")
                implementation("org.lwjgl:lwjgl-stb:${libs.versions.lwjgl.get()}:natives-linux")
                implementation("org.lwjgl:lwjgl-stb:${libs.versions.lwjgl.get()}:natives-macos")
                implementation("org.lwjgl:lwjgl-stb:${libs.versions.lwjgl.get()}:natives-macos-arm64")
                implementation("org.lwjgl:lwjgl-nfd:${libs.versions.lwjgl.get()}:natives-windows")
                implementation("org.lwjgl:lwjgl-nfd:${libs.versions.lwjgl.get()}:natives-linux")
                implementation("org.lwjgl:lwjgl-nfd:${libs.versions.lwjgl.get()}:natives-macos")
                implementation("org.lwjgl:lwjgl-nfd:${libs.versions.lwjgl.get()}:natives-macos-arm64")
                implementation(libs.compose.material3)
                implementation(libs.compose.ui)
                implementation(libs.compose.foundation)
                implementation(compose.desktop.currentOs)
            }
        }

        val jvmTest by getting {
            dependencies {
                implementation(kotlin("test"))
            }
        }

        val linuxX64Main by getting {
            dependencies {
                implementation(libs.lwjgl.core)
                implementation(libs.lwjgl.glfw)
                implementation(libs.lwjgl.opengl)
                implementation("org.lwjgl:lwjgl:${libs.versions.lwjgl.get()}:natives-linux")
                implementation("org.lwjgl:lwjgl-glfw:${libs.versions.lwjgl.get()}:natives-linux")
                implementation("org.lwjgl:lwjgl-opengl:${libs.versions.lwjgl.get()}:natives-linux")
            }
        }

        val mingwX64Main by getting {
            dependencies {
                implementation(libs.lwjgl.core)
                implementation(libs.lwjgl.glfw)
                implementation(libs.lwjgl.opengl)
                implementation("org.lwjgl:lwjgl:${libs.versions.lwjgl.get()}:natives-windows")
                implementation("org.lwjgl:lwjgl-glfw:${libs.versions.lwjgl.get()}:natives-windows")
                implementation("org.lwjgl:lwjgl-opengl:${libs.versions.lwjgl.get()}:natives-windows")
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.adoktl.platform.desktop.LauncherKt"

        nativeDistributions {
            targetFormats(
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Dmg,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Rpm,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Deb,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.AppImage
            )
            packageName = "ADOKTL"
            packageVersion = "1.0.0"
            description = "Alone Dance of Kotlin"
            vendor = "ADOKTL"

            linux {
                packageName = "adoktl"
                debPackageVersion = "0.1.0-1"
            }

            windows {
                menuGroup = "ADOKTL"
                upgradeUuid = "a1b2c3d4-e5f6-7890-abcd-ef0123456789"
            }

            macOS {
                bundleID = "com.adoktl.player"
            }
        }

        buildTypes {
            release {
                proguard {
                    isEnabled = true
                    configurationFiles.from(project.file("proguard-rules.pro"))
                }
            }
        }
    }
}

group = "com.adoktl"
version = "0.1.0"

tasks.register<JavaExec>("runDebugCore") {
    group = "verification"
    mainClass.set("com.adoktl.platform.desktop.DebugCoreKt")
    val compile = kotlin.jvm().compilations.getByName("main")
    classpath = compile.output.allOutputs + configurations.getByName("jvmRuntimeClasspath")
    (project.findProperty("testLevel") as String?)?.let { args = listOf(it) }
}