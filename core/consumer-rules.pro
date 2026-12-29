# Consumer proguard rules for :core module
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keep class kotlin.coroutines.jvm.internal.SpillingKt { *; }
-keep class com.dokar.quickjs.** { *; }
-keep class com.nuvio.engine.** { *; }
-keep class com.bynge.core.js.** { *; }
-keep class com.bynge.core.model.** { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
