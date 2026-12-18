# ADOKTL ProGuard Rules (Desktop)

# Keep Kotlin coroutines
-keepnames class kotlinx.coroutines.** { *; }
-keep class kotlinx.coroutines.** { *; }

# Keep Compose runtime
-keep class androidx.compose.** { *; }

# Keep LWJGL
-keep class org.lwjgl.** { *; }
-keepclassmembers class org.lwjgl.** { *; }
-keep class org.jetbrains.skiko.** { *; }
-keepclassmembers class org.jetbrains.skiko.** { *; }
-keep class com.sun.jna.** { *; }

# Keep ADOKTL core
-keep class com.adoktl.** { *; }

# Keep serialization
-keep class kotlinx.serialization.** { *; }

# Keep XZ compression
-keep class org.tukaani.xz.** { *; }

# Dontwarn for missing native bindings & sun.misc.Unsafe
-dontwarn sun.misc.**
-dontwarn org.lwjgl.**
-dontwarn org.jetbrains.skiko.**
-dontwarn com.adoktl.platform.desktop.DesktopOpenGLBackend