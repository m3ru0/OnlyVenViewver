# Keep Kotlin serialization metadata
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep OnlyHavenViewer data models
-keep class io.onlyhavenviewer.app.data.model.** { *; }

# Suppress harmless OkHttp/Jsoup warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.jsoup.nodes.**
