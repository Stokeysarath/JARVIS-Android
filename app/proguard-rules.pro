# ProGuard rules for Jarvis
-keepattributes *Annotation*
-keepclassmembers class * {
    @androidx.room.Entity <fields>;
}
