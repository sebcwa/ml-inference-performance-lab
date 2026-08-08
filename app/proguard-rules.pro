# Add project specific ProGuard rules here.
# By default, the flags in this file are applied to both the release and debug builds,
# but you can also create buildType-specific rules by adding them to:
#     proguard-{buildType}.pro

# Keep TFLite classes
-keep class org.tensorflow.** { *; }
-keep class org.tensorflow.lite.** { *; }

# Keep benchmark-core data classes for serialization
-keep class com.mlperflab.core.model.** { *; }
-keep class com.mlperflab.core.recommendation.** { *; }

# Kotlin serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class **$$serializer {
    kotlinx.serialization.KSerializer serializer(...);
}
