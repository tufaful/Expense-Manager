# Project-specific R8 / ProGuard keep rules for Expense Manager release builds.

# Keep ML Kit / Firebase ComponentDiscovery registrars (MlKitInitProvider instantiates these via reflection before Application.onCreate)
-keep interface com.google.firebase.components.ComponentRegistrar { *; }
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
    *;
}
-keep class com.google.firebase.components.** { *; }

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

# Keep AndroidX Startup Initializers, Biometric, CameraX config provider & DataTransport backend factory
-keep class * implements androidx.startup.Initializer {
    public <init>();
    *;
}
-keep class androidx.biometric.** {
    public <init>();
    *;
}
-keep class androidx.camera.camera2.Camera2Config$DefaultProvider {
    public <init>();
    *;
}
-keep class com.google.android.datatransport.cct.CctBackendFactory {
    public <init>();
    *;
}

# Keep DataStore Protobuf fields accessed by reflection
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}

# Keep ML Kit Text Recognition & Play Services ModuleInstall classes cleanly
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.common.moduleinstall.**
-keep class com.google.android.gms.common.moduleinstall.** { *; }
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_common.** { *; }
-keep class com.google.android.odml.** { *; }

# Keep annotated classes and members
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

