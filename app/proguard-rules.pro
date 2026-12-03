# Proguard / R8 rules for MineServe

# Preserve JNI boundary methods and classes
-keepclasseswithmembernames class * {
    native <methods>;
}
-keep class com.devwithzachary.mineserve.engine.PtyNative { *; }

# Preserve kotlinx.serialization metadata without blocking R8 optimization on models
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keepclassmembers,includedescriptorclasses class com.devwithzachary.mineserve.**$$serializer {
    *;
}
-keepclassmembers class com.devwithzachary.mineserve.** {
    *** Companion;
}
-keepclassmembers enum com.devwithzachary.mineserve.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# OkHttp & Okio rules
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# Coroutines rules
-dontwarn kotlinx.coroutines.**

# Compose ships its own consumer ProGuard rules; only suppress optional tooling warnings
-dontwarn androidx.compose.**

# Google Play Billing rules (for Play Store builds)
-dontwarn com.android.billingclient.**
-keep class com.android.vending.billing.** { *; }
