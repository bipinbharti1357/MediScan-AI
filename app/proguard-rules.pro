# SQLCipher is called from JNI.
-keep class net.zetetic.database.** { *; }
# LiteRT / TensorFlow Lite is called from JNI.
-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.lite.**

# ML Kit creates its component registrars by reflection. The library's own rule keeps the classes but
# not their constructors, which R8 then removes, and text recognition fails in release builds only.
-keepclassmembers class * implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
}

# Defence in depth: the app does not log, and release builds also drop verbose/debug/info
# calls made by bundled libraries so report content can never reach logcat that way.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
