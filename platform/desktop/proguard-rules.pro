# ADOKTL ProGuard Rules (Desktop)
# Note: default-compose-desktop-rules.pro already keeps kotlin.**, org.jetbrains.skia.**,
# org.jetbrains.skiko.**, and kotlinx.coroutines dispatcher service classes.

# Keep kotlinx.coroutines ServiceLoader implementations (SwingDispatcherFactory, etc.)
-keep class * implements kotlinx.coroutines.internal.MainDispatcherFactory { *; }
-keep class * implements kotlinx.coroutines.CoroutineExceptionHandler { *; }

# Keep kotlinx.serialization generated serializers & annotations
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.adoktl.**$$serializer { *; }
-keepclassmembers class com.adoktl.** {
    *** Companion;
}

# Keep Compose reflection / Lifecycle helpers
-keepnames class androidx.lifecycle.** { *; }
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}

# Keep LWJGL JNI & native bindings
-keep class org.lwjgl.** { *; }
-keepclassmembers class org.lwjgl.** { *; }
-keep class com.sun.jna.** { *; }

# Keep AWT / Swing / Compose desktop reflection entrypoints
-keepclassmembers class androidx.compose.ui.text.platform.** { *; }

# Dontwarn for optional / platform-specific JDK & native references
-dontwarn sun.misc.**
-dontwarn sun.font.**
-dontwarn java.lang.foreign.**
-dontwarn org.lwjgl.**
-dontwarn org.jetbrains.skiko.**
-dontwarn com.adoktl.platform.desktop.DesktopOpenGLBackend

# Keep these hierarchies intact: ProGuard's optimizing/merging pass rewrites
# GlPipeline's interface from GfxPipeline to another interface (UpdateCheckResult),
# which fails at class load with IncompatibleClassChangeError.
-keepattributes PermittedSubclasses, Record, Signature
-optimizations !class/merging/*
-keep interface com.adoktl.render.gfx.** { *; }
-keep class * implements com.adoktl.render.gfx.GfxPipeline { *; }
-keep interface com.adoktl.version.** { *; }
