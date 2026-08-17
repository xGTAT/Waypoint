# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in the Android SDK tools proguard configuration.

# Keep Moshi adapters
-keep class com.waypoint.app.data.model.** { *; }
-keepclassmembers class com.waypoint.app.data.model.** { *; }

# Keep Retrofit interfaces
-keep,allowobfuscation interface com.waypoint.app.data.api.WaypointApi

# Moshi
-keepclasseswithmembers class * {
    @com.squareup.moshi.* <methods>;
}
-keep @com.squareup.moshi.JsonQualifier interface *
-keepclassmembers @com.squareup.moshi.JsonClass class * extends java.lang.Enum {
    <fields>;
}

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**

# Ktor
-dontwarn io.ktor.**
