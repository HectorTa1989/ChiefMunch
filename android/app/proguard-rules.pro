# ChiefMunch ProGuard rules

# Keep Kotlin serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class **$$serializer { *; }
-keep @kotlinx.serialization.Serializable class * { *; }
-keepclassmembers @kotlinx.serialization.Serializable class * {
    *** Companion;
    *** serializer(...);
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# RevenueCat
-keep class com.revenuecat.purchases.** { *; }
-keep class com.revenuecat.purchases.interfaces.** { *; }

# Health Connect
-keep class androidx.health.connect.** { *; }

# Glance widgets
-keep class androidx.glance.** { *; }

# Data models (must survive serialization)
-keep class com.hectorta.chiefmunch.models.** { *; }

# CameraX
-keep class androidx.camera.core.** { *; }
-keep class androidx.camera.camera2.** { *; }
-keep class androidx.camera.lifecycle.** { *; }
-keep class androidx.camera.view.** { *; }

# ML Kit barcode
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }
-keep class com.google.firebase.components.** { *; }
-keep class * implements com.google.firebase.components.ComponentRegistrar { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.internal.mlkit_**
-dontwarn com.google.firebase.components.**

# Play App Update
-keep class com.google.android.play.core.** { *; }
-dontwarn com.google.android.play.core.**

# Vico charts
-keep class com.patrykandpatrick.vico.** { *; }

# DataStore Preferences
-keep class androidx.datastore.** { *; }

# Security Crypto (EncryptedSharedPreferences)
-keep class androidx.security.crypto.** { *; }
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.crypto.tink.**

# Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** { *; }

# Prevent stripping enum companion
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep the Application class and AppContainer dependency injection
-keep class com.hectorta.chiefmunch.ChiefMunchApp { *; }
-keep class com.hectorta.chiefmunch.AppContainer { *; }

# Keep all ViewModels and their constructors to prevent instantiation crashes
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}

# Keep all repositories, services, and UI screens
-keep class com.hectorta.chiefmunch.data.** { *; }
-keep class com.hectorta.chiefmunch.services.** { *; }
-keep class com.hectorta.chiefmunch.ui.** { *; }

# Jetpack WorkManager (prevents WorkDatabase_Impl instantiation crash)
-keep class androidx.work.** { *; }
-dontwarn androidx.work.**

# Jetpack Room and dynamic implementation classes
-keep class androidx.room.** { *; }
-dontwarn androidx.room.**
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class * extends androidx.room.migration.Migration { *; }
-keep class * extends androidx.room.SharedSQLiteStatement { *; }


