# Cura ProGuard rules.
# Debug builds are not minified; these rules keep release builds safe.

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.cura.medicalai.** {
    *** Companion;
}
-keepclasseswithmembers class com.cura.medicalai.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Retrofit
-keepattributes Signature, Exceptions, *Annotation*
-keep class retrofit2.** { *; }
-keepclasseswithmembers class * {
    @retrofit2.http.* <methods>;
}
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations

# OkHttp
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Keep model classes used with (de)serialization
-keep class com.cura.medicalai.data.model.** { *; }
-keep class com.cura.medicalai.rag.model.** { *; }
-keep class com.cura.medicalai.ai.model.** { *; }

# AndroidX Biometric / Security crypto
-keep class androidx.biometric.** { *; }
-keep class androidx.security.crypto.** { *; }
