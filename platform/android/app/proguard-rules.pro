# ADOKTL Android R8 / ProGuard Rules

-keep class com.adoktl.android.MainActivity { *; }

# Keep kotlinx.coroutines ServiceLoader implementations (AndroidDispatcherFactory, etc.)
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

# Preserve line numbers for readable crash stacktraces
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile
