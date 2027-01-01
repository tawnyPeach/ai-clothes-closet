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
-keep @kotlinx.serialization.Serializable class com.aicloset.app.** { *; }
-keepclassmembers class com.aicloset.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.aicloset.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room entities and database
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class com.aicloset.app.** { *; }

# Ktor / OkHttp / Coroutines
-dontwarn io.ktor.**
-dontwarn org.slf4j.**
-keep class io.ktor.** { *; }

# Jetpack Glance widgets
-keep class androidx.glance.** { *; }
-keep class com.aicloset.app.widget.** { *; }

# WorkManager workers and domain models
-keep class * extends androidx.work.CoroutineWorker { *; }
-keep class com.aicloset.app.data.worker.** { *; }
-keep class com.aicloset.app.domain.model.** { *; }

