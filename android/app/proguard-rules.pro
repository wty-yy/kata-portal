# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.katastack.portal.model.**$$serializer { *; }
-keepclassmembers class io.katastack.portal.model.** {
    *** Companion;
}
-keepclasseswithmembers class io.katastack.portal.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.katastack.portal.update.**$$serializer { *; }
-keepclassmembers class io.katastack.portal.update.** {
    *** Companion;
}
-keepclasseswithmembers class io.katastack.portal.update.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# WebView JavascriptInterface bridges
-keepclassmembers class io.katastack.portal.webview.KataPortalChromeBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class io.katastack.portal.webview.KataPortalNotifyBridge {
    @android.webkit.JavascriptInterface <methods>;
}

# ZXing
-dontwarn com.google.zxing.**
