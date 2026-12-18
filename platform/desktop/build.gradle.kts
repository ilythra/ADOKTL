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

val bundledResourcePackDir = layout.buildDirectory.dir("generated/adoktlBundledPack")

val syncDesktopBundledResources by tasks.registering(Sync::class) {
    into(bundledResourcePackDir)
    if (isFullVariant) {
        val packTask = project(":core").tasks.named("buildResourcePack")
        dependsOn(packTask)
        from(packTask.map { it.outputs.files.singleFile })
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

dependencies {
    uberJarRuntime("org.jetbrains.skiko:skiko-awt-runtime-windows-x64:0.8.18")
    uberJarRuntime("org.jetbrains.skiko:skiko-awt-runtime-linux-x64:0.8.18")
    uberJarRuntime("org.jetbrains.skiko:skiko-awt-runtime-macos-x64:0.8.18")
    uberJarRuntime("org.jetbrains.skiko:skiko-awt-runtime-macos-arm64:0.8.18")
}

compose.desktop {
    application {
        mainClass = "com.adoktl.platform.desktop.LauncherKt"

        nativeDistributions {
            modules(
                "jdk.unsupported",
                "java.management",
                "java.naming",
                "java.logging",
                "java.sql",
                "jdk.crypto.ec"
            )
            targetFormats(
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Dmg,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Rpm,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Deb,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.AppImage
            )
            val verParts = parsedVersion.coreVersion.split('.').map { it.toIntOrNull() ?: 0 }
            val nativeMajor = verParts.getOrElse(0) { 1 }.coerceAtLeast(1)
            val nativePkgVersion = "$nativeMajor.${verParts.getOrElse(1) { 0 }}.${verParts.getOrElse(2) { 0 }}"

            packageName = "ADOKTL"
            packageVersion = nativePkgVersion
            description = "Pure ADOFAI Chart Player"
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

val packageUberJar by tasks.registering(Jar::class) {
    group = "distribution"
    description = "Packages a cross-platform fat JAR (base or full depending on adoktl.variant)."
    dependsOn("jvmJar")
    archiveBaseName.set("adoktl-jvm-all-${parsedVersion.variant}")
    archiveVersion.set("")
    archiveClassifier.set("")
    destinationDirectory.set(layout.buildDirectory.dir("uberJars"))
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    manifest {
        attributes("Main-Class" to "com.adoktl.platform.desktop.LauncherKt")
    }
    val jvmJarTask = tasks.named<Jar>("jvmJar")
    from(jvmJarTask.map { zipTree(it.archiveFile.get().asFile) })
    from(configurations.named("jvmRuntimeClasspath").map { cfg ->
        cfg.map { f -> if (f.isDirectory) f else zipTree(f) }
    }) {
        exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/MANIFEST.MF", "module-info.class")
    }
    from(uberJarRuntime.elements.map { elems ->
        elems.map { elem ->
            val f = elem.asFile
            if (f.isDirectory) f else zipTree(f)
        }
    }) {
        exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/MANIFEST.MF", "module-info.class")
    }
}

val packageLaunchScripts by tasks.registering {
    group = "distribution"
    description = "Generates self-contained .ps1 and .sh launchers embedding the Uber JAR."
    dependsOn(packageUberJar)
    val jarOut = packageUberJar.flatMap { it.archiveFile }
    val outDir = layout.buildDirectory.dir("launchScripts")
    inputs.file(jarOut)
    inputs.property("rawTag", parsedVersion.rawTag)
    inputs.property("variant", parsedVersion.variant)
    outputs.dir(outDir)
    doLast {
        val jar = jarOut.get().asFile
        val dir = outDir.get().asFile
        AdoktlPackaging.writeSelfExtractingPs1(
            jarFile = jar,
            outPs1 = File(dir, "adoktl-jvm-all-${parsedVersion.variant}.ps1"),
            versionTag = parsedVersion.rawTag,
            variant = parsedVersion.variant
        )
        AdoktlPackaging.writeSelfExtractingSh(
            jarFile = jar,
            outSh = File(dir, "adoktl-jvm-all-${parsedVersion.variant}.sh"),
            versionTag = parsedVersion.rawTag,
            variant = parsedVersion.variant
        )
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
