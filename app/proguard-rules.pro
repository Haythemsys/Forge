# Add project specific ProGuard rules here.

# Keep Kotlin Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep domain models
-keep class com.motionforge.domain.model.** { *; }
-keep class com.motionforge.engine.** { *; }

# FFmpeg-kit
-keep class com.arthenica.ffmpegkit.** { *; }
