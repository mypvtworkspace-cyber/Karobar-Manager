# Add project specific ProGuard rules here.
# Preserve line numbers for anonymized crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Firestore & Firebase deserialized models
-keep @androidx.annotation.Keep class * { *; }
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * { *; }
-keepclassmembers class com.example.data.remote.** { *; }

# Domain models & enums used in Room/Firestore/Navigation serialization
-keep class com.example.domain.model.** { *; }
-keepclassmembers enum com.example.domain.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Room Database & Entities
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class com.example.data.local.** { *; }
-keep @androidx.room.Dao interface com.example.data.local.** { *; }
-dontwarn androidx.room.paging.**

# Jetpack Credential Manager & Google Identity Services
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn com.google.errorprone.annotations.**

# Strip verbose and debug logs from release bytecode
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}
