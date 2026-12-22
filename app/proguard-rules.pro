# Project-specific R8 / ProGuard keep rules for Expense Manager release builds.

# Keep Room database, entities, and DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *

# Keep AppWidgetProviders & WorkManager workers declared in Manifest / instantiated by reflection
-keep class com.example.widget.** { *; }
-keep class * extends androidx.work.CoroutineWorker { *; }

# Keep AndroidX Biometric, ML Kit Text Recognition & Play Services ModuleInstall classes cleanly
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.common.moduleinstall.**
-keep class com.google.android.gms.common.moduleinstall.** { *; }
-keep class com.google.mlkit.vision.text.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_common.** { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep <methods>;
}
