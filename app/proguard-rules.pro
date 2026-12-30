# Preserve Media3 & NextLib FFmpeg JNI bridges
-keep class io.github.anilbeesetti.nextlib.media3ext.** { *; }
-dontwarn io.github.anilbeesetti.nextlib.media3ext.**
-keepclassmembers class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Keep native methods everywhere (FFmpeg, libass, dav1d JNI)
-keepclasseswithmembernames class * {
    native <methods>;
}

# Preserve Parcelable & Enum reflection
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Preserve youtubedl-android (yt-dlp + ffmpeg) and Jackson VideoInfo/VideoFormat reflection
-keep class com.yausername.** { *; }
-keepclassmembers class com.yausername.** { *; }
-dontwarn com.yausername.**
-keep class com.fasterxml.jackson.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.**

# Strip debug logs in release
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}
