# Nearby Connections / BouncyCastle 保留
-keep class com.google.android.gms.nearby.** { *; }
-keep class org.bouncycastle.** { *; }

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.meshlink.emergency.**$$serializer { *; }
-keepclassmembers class com.meshlink.emergency.** {
    *** Companion;
}
-keepclasseswithmembers class com.meshlink.emergency.** {
    kotlinx.serialization.KSerializer serializer(...);
}
