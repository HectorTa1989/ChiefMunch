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

# Prevent stripping enum companion
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
