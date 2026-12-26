# ProGuard / R8 rules for Fidel Cut (Amharic / Ge'ez Video Editor)

# Keep line numbers for crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Media3 / ExoPlayer / Transformer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Firebase AI Logic & App Check
-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**

# Keep foreground export service & voice edit models
-keep class com.example.amharicvideoeditor.engine.ExportForegroundService { *; }
-keep class com.example.amharicvideoeditor.domain.** { *; }
-keep class com.example.amharicvideoeditor.ai.** { *; }

# Kotlin Coroutines
-dontwarn kotlinx.coroutines.**
-keepclassmembernames class kotlinx.** {
    volatile <fields>;
}

# AndroidX Annotations & Guava ImmutableList (used by Media3 OverlayEffect)
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.checkerframework.**
-dontwarn javax.annotation.**
