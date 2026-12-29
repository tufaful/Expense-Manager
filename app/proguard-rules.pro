# Project-specific R8 / ProGuard keep rules for Expense Manager release builds.

# Keep Room database, generated *_Impl classes, entities, and DAOs
-keep class * extends androidx.room.RoomDatabase {
    public <init>();
    *;
}
-keep @androidx.room.Entity class * {
    <init>(...);
    <fields>;
    <methods>;
}
-keep @androidx.room.Dao interface * { *; }
-keep class com.example.data.local.**_Impl {
    public <init>();
    *;
}

# Keep AppWidgetProviders & WorkManager workers / mergers declared in Manifest or instantiated by reflection
-keep class com.example.widget.** { *; }
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
    *;
}
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
    *;
}
-keep class * extends androidx.work.InputMerger {
    public <init>();
}

# Keep AndroidX Startup Initializers & Biometric
-keep class * implements androidx.startup.Initializer {
    public <init>();
    *;
}
-keep class androidx.biometric.** {
    public <init>();
    *;
}

# Keep DataStore Protobuf fields accessed by reflection
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}

# Keep annotated classes and members
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

