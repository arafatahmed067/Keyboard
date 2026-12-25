# Keep InputMethodService and companion activity intact
-keep public class com.lipi.keyboard.ime.LipiInputMethodService
-keep public class com.lipi.keyboard.ui.companion.MainActivity
-keepattributes *Annotation*

# Keep enum names used by DataStore Preferences valueOf()
-keepclassmembers enum com.lipi.keyboard.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
