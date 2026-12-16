# ComponentX R8 / ProGuard rules
# Keep kotlinx.serialization runtime & generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep all @Serializable models in com.componentx
-keep,includedescriptorclasses class com.componentx.**$$serializer { *; }
-keepclassmembers class com.componentx.** {
    *** Companion;
}
-keepclasseswithmembers class com.componentx.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class com.componentx.** { *; }

# Keep Android AppWidget providers, receivers, activities & WorkManager workers
-keep public class * extends android.appwidget.AppWidgetProvider
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends androidx.work.CoroutineWorker
-keep public class * extends androidx.work.Worker
