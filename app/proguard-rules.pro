# Keep WebView JavaScriptInterface bridge methods intact under R8 minification
-keepclassmembers class com.example.ui.screens.** {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes *Annotation*

# OkHttp optional platform TLS providers (not bundled on Android)
-dontwarn org.bouncycastle.jsse.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn okhttp3.internal.platform.**
