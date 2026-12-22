# Project-specific R8 / ProGuard keep rules for Expense Manager release builds.

# Keep Room database, entities, and DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *

# Keep AppWidgetProviders & WorkManager workers declared in Manifest / instantiated by reflection
-keep class com.example.widget.** { *; }
-keep class * extends androidx.work.CoroutineWorker { *; }

# Keep AndroidX Biometric & ML Kit Text Recognition classes cleanly
-dontwarn com.google.mlkit.**
-keepclassmembers class * {
    @androidx.annotation.Keep <methods>;
}
