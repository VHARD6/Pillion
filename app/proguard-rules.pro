# Minimal R8 rules for Pillion (zero AndroidX/reflection dependencies)
# Android components (Activities, Services, Receivers) are auto-kept by aapt_rules.txt.

# Strip verbose debug logs in release builds to shrink DEX and reduce runtime allocations
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
