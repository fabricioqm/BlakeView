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
