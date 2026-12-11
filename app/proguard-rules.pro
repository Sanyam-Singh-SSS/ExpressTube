-keepattributes *Annotation*
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-dontwarn org.mozilla.javascript.**
-dontwarn org.schabi.newpipe.**
