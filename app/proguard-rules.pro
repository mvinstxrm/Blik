# Blik R8 / ProGuard keep rules

# Kotlin Serialization & Coroutines
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class app.blik.**$$serializer { *; }
-keepclassmembers class app.blik.** { *** Companion; }
-keep,includedescriptorclasses class com.example.**$$serializer { *; }
-keepclassmembers class com.example.** { *** Companion; }
-keep @kotlinx.serialization.Serializable class com.example.** { *; }
-keep @kotlinx.serialization.Serializable class app.blik.** { *; }

# Retrofit & OkHttp & Moshi
-keepattributes Signature
-keepattributes Exceptions
-dontwarn okhttp3.**
-dontwarn okio.**
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-keep class com.squareup.moshi.** { *; }

# Tink & Crypto & SQLCipher
-keep class com.google.crypto.tink.** { *; }
-keep class net.zetetic.** { *; }
-keep class net.sqlcipher.** { *; }
-dontwarn org.signal.libsignal.**
-keep class org.signal.libsignal.** { *; }

# Room
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Media3 / ExoPlayer & CameraX & Lottie & Coil & ZXing & LiveKit
-keep class androidx.media3.** { *; }
-keep class androidx.camera.** { *; }
-keep class com.airbnb.lottie.** { *; }
-keep class coil.** { *; }
-keep class com.google.zxing.** { *; }
-dontwarn io.livekit.**
-keep class io.livekit.** { *; }
-dontwarn org.webrtc.**
-keep class org.webrtc.** { *; }

# Firebase Firestore, Auth & Credential Manager
-keepattributes *Annotation*
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.* <fields>;
}
-keep class androidx.credentials.** { *; }
-dontwarn androidx.credentials.**
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class com.google.android.gms.auth.** { *; }
-keep class com.google.firebase.auth.** { *; }

# Strip debug Logcat in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
