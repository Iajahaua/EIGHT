# Proguard / R8 rules for :app & :core modules
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod, SourceFile, LineNumberTable, RuntimeVisibleAnnotations, AnnotationDefault

# Native P2P / QuickJS engines (JNI + reflection)
-keep class com.nuvio.engine.** { *; }
-keep class com.dokar.quickjs.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# Android WebView JavascriptInterface (HeadlessWebResolver & YouTube Player)
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.pierfrancescosoffritti.androidyoutubeplayer.** { *; }
-keep class com.bynge.core.browser.** { *; }

# JS Plugin Engine, Addons, Models & Network Serialization
-keep class com.bynge.core.js.** { *; }
-keep class com.bynge.core.model.** { *; }
-keep class com.bynge.core.addons.** { *; }
-keep class com.bynge.core.streams.** { *; }
-keep class com.bynge.core.p2p.** { *; }
-keep class com.bynge.core.debrid.** { *; }
-keep class com.bynge.core.sync.** { *; }
-keep class com.bynge.core.util.** { *; }
-keep class org.jsoup.** { *; }

# Kotlinx Serialization (@Serializable models across app & core)
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1>$$serializer {
    *;
}
-keep @kotlinx.serialization.Serializable class com.bynge.** { *; }
-keep class com.bynge.**$Companion { *; }
-keep class com.bynge.**$$serializer { *; }

# Room Database (reflection lookup of *_Impl, Entities, DAOs, Migrations)
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class com.bynge.data.local.** { *; }
-keep @androidx.room.Entity class com.bynge.** { *; }
-keep @androidx.room.Dao interface com.bynge.** { *; }
-keep class **_Impl { *; }

# Media3 / ExoPlayer & FFmpeg Decoder
-keep class androidx.media3.** { *; }
-keep class org.jellyfin.media3.** { *; }
-dontwarn androidx.media3.**
-dontwarn org.jellyfin.media3.**

# OkHttp / Coil / Coroutines / Suppress benign warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
-dontwarn com.google.errorprone.annotations.**
