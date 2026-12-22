# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.impuls.app.**$$serializer { *; }
-keepclassmembers class com.impuls.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.impuls.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Navigation 3 NavKey routes
-keep class * implements androidx.navigation3.runtime.NavKey { *; }

# Room entities, DAOs, database
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class com.impuls.app.** { *; }
-keep @androidx.room.Dao interface com.impuls.app.** { *; }

# WorkManager workers
-keep class com.impuls.app.work.CaptureProcessWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }
-keep class com.impuls.app.work.MorningDigestWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }

# App widgets, receivers, services
-keep class com.impuls.app.widget.ImpulsWidgetReceiver { *; }
-keep class com.impuls.app.notifications.ReminderReceiver { *; }
-keep class com.impuls.app.notifications.BootReceiver { *; }
-keep class com.impuls.app.tile.ImpulsTileService { *; }

# OkHttp / Okio optional platform dependencies
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
