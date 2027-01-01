# Keep kotlinx.serialization annotations and serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.aicloset.app.**$$serializer { *; }
-keepclassmembers class com.aicloset.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.aicloset.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
