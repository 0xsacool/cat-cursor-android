# Keep entrypoints declared in AndroidManifest cleanly (R8 keeps manifest entries automatically,
# and preserving line numbers + readable class names makes BYD DiLink debugging much easier).
-dontobfuscate
-keepattributes SourceFile,LineNumberTable,*Annotation*

-keep class com.catcursor.atto3.MainActivity { *; }
-keep class com.catcursor.atto3.overlay.CatOverlayService { *; }
-keep class com.catcursor.atto3.overlay.BootReceiver { *; }
-keep class com.catcursor.atto3.overlay.** { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
