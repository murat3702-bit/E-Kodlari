# Coroutines
-keepclassmembers class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# Navigation Compose
-keepnames class * extends androidx.navigation.Navigator
-keepclassmembers class * extends androidx.navigation.Navigator {
    @androidx.navigation.Navigator$Name <fields>;
}
