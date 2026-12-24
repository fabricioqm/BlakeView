# Navigation type-safe routes are @Serializable classes; keep their serializers.
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepattributes *Annotation*, InnerClasses, Signature
# Navigation's hasRoute(KClass) resolves serializers of route objects by reflection (INSTANCE field).
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    public static ** INSTANCE;
}

# PRIVACY: the released app writes nothing to Android's log. Libraries (the video player above all)
# log errors with the path and name of the file, and a log can end up in a bug report.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
    public static int println(...);
}
