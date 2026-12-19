plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

val rawVersionInput = (project.findProperty("adoktl.version") as String?)
    ?: System.getenv("ADOKTL_VERSION_TAG")
    ?: rootProject.version.toString()
val variantInput = (project.findProperty("adoktl.variant") as String?)
    ?: System.getenv("ADOKTL_VARIANT")
    ?: "full"

val parsedVersion = AdoktlPackaging.parseVersion(rawVersionInput, variantInput)
val isFullVariant = parsedVersion.variant == "full"

val hostUberTarget = run {
    val os = System.getProperty("os.name").lowercase()
    val arch = System.getProperty("os.arch").lowercase()
    when {
        os.contains("win") -> "windows-x64"
        os.contains("mac") || os.contains("darwin") ->
            if (arch.contains("aarch64") || arch.contains("arm64")) "macos-arm64" else "macos-x64"
        else -> "linux-x64"
    }
}

val uberTarget = ((project.findProperty("adoktl.target") as String?)
    ?: System.getenv("ADOKTL_TARGET")
    ?: hostUberTarget).lowercase()

val expectedLwjglNativeTag: String? = when (uberTarget) {
    "windows-x64" -> "windows"
    "linux-x64" -> "linux"
    "macos-x64" -> "macos"
    "macos-arm64" -> "macos-arm64"
    "all" -> null
    else -> throw GradleException("Unsupported adoktl.target='$uberTarget'. Expected one of: windows-x64, linux-x64, macos-x64, macos-arm64, all")
}

val bundledResourcePackDir = layout.buildDirectory.dir("generated/adoktlBundledPack")

val syncDesktopBundledResources by tasks.registering {
    val assetsDir = rootProject.file("shared-assets")
    val fullI18nDir = rootProject.file("shared-i18n/full")
    val outDir = bundledResourcePackDir
    val rawTag = parsedVersion.rawTag
    val full = isFullVariant
    inputs.dir(assetsDir)
    inputs.dir(fullI18nDir)
    inputs.property("isFull", full)
    inputs.property("rawTag", rawTag)
    outputs.dir(outDir)
    doLast {
        val dir = outDir.get().asFile
        if (full) {
            AdoktlPackaging.syncUnpackedResources(assetsDir, fullI18nDir, rawTag, dir)
        } else {
            if (dir.exists()) dir.deleteRecursively()
            dir.mkdirs()
        }
    }
}

val uberJarRuntime by configurations.creating {
    isCanBeResolved = true
    isCanBeConsumed = false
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
            resources.srcDir(syncDesktopBundledResources)
            dependencies {
                implementation(project(":ui"))
                implementation(libs.kotlin.coroutines.core)
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:${libs.versions.coroutines.get()}")
                implementation(libs.lwjgl.core)
                implementation(libs.lwjgl.glfw)
                implementation(libs.lwjgl.opengl)
                implementation(libs.lwjgl.vulkan)
                implementation(libs.lwjgl.shaderc)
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
                implementation("org.lwjgl:lwjgl-shaderc:${libs.versions.lwjgl.get()}:natives-windows")
                implementation("org.lwjgl:lwjgl-shaderc:${libs.versions.lwjgl.get()}:natives-linux")
                implementation("org.lwjgl:lwjgl-shaderc:${libs.versions.lwjgl.get()}:natives-macos")
                implementation("org.lwjgl:lwjgl-shaderc:${libs.versions.lwjgl.get()}:natives-macos-arm64")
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

dependencies {
    when (uberTarget) {
        "windows-x64" -> uberJarRuntime("org.jetbrains.skiko:skiko-awt-runtime-windows-x64:0.8.18")
        "linux-x64" -> uberJarRuntime("org.jetbrains.skiko:skiko-awt-runtime-linux-x64:0.8.18")
        "macos-x64" -> uberJarRuntime("org.jetbrains.skiko:skiko-awt-runtime-macos-x64:0.8.18")
        "macos-arm64" -> uberJarRuntime("org.jetbrains.skiko:skiko-awt-runtime-macos-arm64:0.8.18")
        else -> {
            uberJarRuntime("org.jetbrains.skiko:skiko-awt-runtime-windows-x64:0.8.18")
            uberJarRuntime("org.jetbrains.skiko:skiko-awt-runtime-linux-x64:0.8.18")
            uberJarRuntime("org.jetbrains.skiko:skiko-awt-runtime-macos-x64:0.8.18")
            uberJarRuntime("org.jetbrains.skiko:skiko-awt-runtime-macos-arm64:0.8.18")
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.adoktl.platform.desktop.LauncherKt"

        // JVM starts with the Aqua (light) appearance when it is not launched from a
        // .app bundle, which makes AppKit dialogs and window title bars ignore the
        // system dark mode.
        jvmArgs += listOf("-Dapple.awt.application.appearance=system")

        nativeDistributions {
            modules(
                "jdk.unsupported",
                "java.management",
                "java.naming",
                "java.logging",
                "java.sql",
                "jdk.crypto.ec"
            )
            // Compose Desktop only accepts the host OS formats: declaring AppImage on
            // macOS fails configuration with "Unexpected target format for MacOS".
            val hostOs = System.getProperty("os.name").lowercase()
            when {
                hostOs.contains("mac") -> targetFormats(
                    org.jetbrains.compose.desktop.application.dsl.TargetFormat.Dmg
                )
                hostOs.contains("win") -> targetFormats(
                    org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi
                )
                else -> targetFormats(
                    org.jetbrains.compose.desktop.application.dsl.TargetFormat.Rpm,
                    org.jetbrains.compose.desktop.application.dsl.TargetFormat.Deb,
                    org.jetbrains.compose.desktop.application.dsl.TargetFormat.AppImage
                )
            }
            val verParts = parsedVersion.coreVersion.split('.').map { it.toIntOrNull() ?: 0 }
            val nativeMajor = verParts.getOrElse(0) { 1 }.coerceAtLeast(1)
            val nativePkgVersion = "$nativeMajor.${verParts.getOrElse(1) { 0 }}.${verParts.getOrElse(2) { 0 }}"
            packageName = "ADOKTL"
            packageVersion = nativePkgVersion
            description = "Pure player"
            vendor = "ADOKTL"

            linux {
                packageName = "adoktl"
                debPackageVersion = "${parsedVersion.coreVersion}-1"
                iconFile.set(rootProject.file("assets/icon/adoktl_icon.png"))
            }

            windows {
                menuGroup = "ADOKTL"
                upgradeUuid = "a1b2c3d4-e5f6-7890-abcd-ef0123456789"
                iconFile.set(rootProject.file("assets/icon/adoktl_icon.ico"))
            }

            macOS {
                bundleID = "com.adoktl.player"
                iconFile.set(rootProject.file("assets/icon/adoktl_icon.icns"))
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

val lwjglNativeRegex = Regex("""-natives-(windows|linux|macos-arm64|macos)(?:[-.]|$)""")

val packageUberJar by tasks.registering(Jar::class) {
    group = "distribution"
    description = "Packages a ProGuard-shrunk platform-specific fat JAR (target=$uberTarget, variant=${parsedVersion.variant})."
    val proguardTask = tasks.named("proguardReleaseJars")
    dependsOn(proguardTask)
    archiveBaseName.set("adoktl-jvm-${uberTarget}-${parsedVersion.variant}")
    archiveVersion.set("")
    archiveClassifier.set("")
    destinationDirectory.set(layout.buildDirectory.dir("uberJars"))
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    manifest {
        attributes("Main-Class" to "com.adoktl.platform.desktop.LauncherKt")
    }
    val proguardDir = layout.buildDirectory.dir("compose/tmp/main-release/proguard")
    from(proguardDir.map { dir ->
        val files = dir.asFile.listFiles()?.filter { it.isFile && it.extension == "jar" } ?: emptyList()
        files.filter { f ->
            if (f.name.startsWith("skiko-awt-runtime-")) return@filter false
            val targetTag = expectedLwjglNativeTag
            if (targetTag != null) {
                val match = lwjglNativeRegex.find(f.name)
                if (match != null && match.groupValues[1] != targetTag) {
                    return@filter false
                }
            }
            true
        }.map { zipTree(it) }
    }) {
        exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/MANIFEST.MF", "module-info.class", "META-INF/versions/*/module-info.class")
    }
    from(uberJarRuntime.elements.map { elems ->
        elems.map { elem ->
            val f = elem.asFile
            if (f.isDirectory) f else zipTree(f)
        }
    }) {
        exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/MANIFEST.MF", "module-info.class", "META-INF/versions/*/module-info.class")
    }
}

val packageLaunchScripts by tasks.registering {
    group = "distribution"
    description = "Generates self-contained .ps1 (Windows) and .sh (Linux/macOS full-only) launchers embedding the Uber JAR."
    dependsOn(packageUberJar)
    val jarOut = packageUberJar.flatMap { it.archiveFile }
    val outDir = layout.buildDirectory.dir("launchScripts")
    inputs.file(jarOut)
    inputs.property("rawTag", parsedVersion.rawTag)
    inputs.property("variant", parsedVersion.variant)
    inputs.property("target", uberTarget)
    outputs.dir(outDir)
    doLast {
        val jar = jarOut.get().asFile
        val dir = outDir.get().asFile
        if (uberTarget == "windows-x64" || uberTarget == "all") {
            AdoktlPackaging.writeSelfExtractingPs1(
                jarFile = jar,
                outPs1 = File(dir, "adoktl-jvm-${uberTarget}-${parsedVersion.variant}.ps1"),
                versionTag = parsedVersion.rawTag,
                variant = parsedVersion.variant
            )
        }
        if (uberTarget != "windows-x64" && isFullVariant) {
            AdoktlPackaging.writeSelfExtractingSh(
                jarFile = jar,
                outSh = File(dir, "adoktl-jvm-${uberTarget}-full.sh"),
                versionTag = parsedVersion.rawTag,
                variant = parsedVersion.variant
            )
        }
    }
}

tasks.withType<Test>().configureEach {
    systemProperty("adoktl.testAssetsDir", rootProject.file("shared-assets").absolutePath)
    systemProperty("adoktl.testI18nDir", rootProject.file("shared-i18n/full").absolutePath)
    systemProperty("adoktl.resourceRoot", layout.buildDirectory.dir("testResourceRoot").get().asFile.absolutePath)
}

group = "com.adoktl"
version = parsedVersion.coreVersion

tasks.matching { it.name == "run" && it is JavaExec }.configureEach {
    val rootPath = rootProject.projectDir.toPath().normalize()
    val snapshotsRoot = layout.buildDirectory.dir("run-snapshots")
    val objectFactory = project.objects
    doFirst {
        val exec = this as JavaExec
        val baseDir = snapshotsRoot.get().asFile
        if (baseDir.isDirectory) {
            baseDir.listFiles()?.forEach { oldDir ->
                if (oldDir.isDirectory) {
                    runCatching { oldDir.deleteRecursively() }
                }
            }
        }
        val launchDir = File(baseDir, "launch-${System.nanoTime()}").apply { mkdirs() }
        var idx = 0
        val isolated = exec.classpath.files.mapNotNull { entry ->
            if (!entry.exists()) return@mapNotNull null
            if (entry.toPath().normalize().startsWith(rootPath)) {
                val target = File(launchDir, "${idx++}-${entry.name}")
                if (entry.isDirectory) {
                    entry.copyRecursively(target, overwrite = true)
                } else {
                    entry.copyTo(target, overwrite = true)
                }
                target
            } else {
                entry
            }
        }
        exec.classpath = objectFactory.fileCollection().from(isolated)
    }
}

tasks.register<JavaExec>("runDebugCore") {
    group = "verification"
    mainClass.set("com.adoktl.platform.desktop.DebugCoreKt")
    val compile = kotlin.jvm().compilations.getByName("main")
    classpath = compile.output.allOutputs + configurations.getByName("jvmRuntimeClasspath")
    (project.findProperty("testLevel") as String?)?.let { args = listOf(it) }
}
