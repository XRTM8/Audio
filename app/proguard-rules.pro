# Media3 proguard rules
-keep class androidx.media3.session.** { *; }
-keep class androidx.media3.exoplayer.** { *; }

# Room
-keep class * extends androidx.room.RoomDatabase

# jaudiotagger
-dontwarn org.jaudiotagger.**
-keep class org.jaudiotagger.** { *; }

# Keep Immutable Data Models
-keep class com.otium.audio.data.model.** { *; }
-keep class com.otium.audio.data.update.UpdateInfo { *; }
-keep class com.otium.audio.data.update.UpdateCheckOutcome { *; }
-keep class com.otium.audio.ui.viewmodel.** { *; }
-keep class com.otium.audio.ui.screens.PlayerDeckStyle { *; }
