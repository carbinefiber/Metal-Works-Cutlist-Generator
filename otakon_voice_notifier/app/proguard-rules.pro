# OkHttp
-keepclassmembers class okhttp3.* {
    *;
}
-dontwarn okhttp3.**

# WorkManager
-dontandroidx.work**

# Media3
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# TTS
-dontwarn android.speech.tts.**
