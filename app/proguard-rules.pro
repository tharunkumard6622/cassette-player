# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.

# --- Room Database, Entities, DAOs ---
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keepclassmembers class com.example.data.db.** {
    <init>(...);
    *;
}
-keep class com.example.data.db.TapeDatabase_Impl { *; }

# --- Media3 Session Service & Custom Audio Processor ---
-keep class com.example.playback.TapeDeckPlaybackService { *; }
-keep class com.example.playback.AudioSpectrumProcessor { *; }
-keep class com.example.playback.AudioSpectrumProcessor$* { *; }
-keep class androidx.media3.exoplayer.audio.TeeAudioProcessor { *; }
-keep class androidx.media3.exoplayer.audio.TeeAudioProcessor$AudioBufferSink { *; }
-keepclassmembers class * extends androidx.media3.session.MediaSessionService { *; }
-keep class androidx.media3.common.** { *; }
-keepclassmembers class * implements androidx.media3.common.Bundleable {
    public static final androidx.media3.common.Bundleable$Creator CREATOR;
}
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

# --- Kotlin Coroutines ---
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembernames class kotlinx.coroutines.** {
    volatile <fields>;
}
-keepclassmembers class kotlinx.coroutines.android.AndroidDispatcherFactory {
    public <init>();
}
-dontwarn kotlinx.coroutines.debug.**
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
