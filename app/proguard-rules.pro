# R8 for release builds (2026-12-02, "가볍게"). Deliberately conservative: it only drops the unused parts of the
# libraries (Kotlin standard library, ONNX Runtime's Java side). The app's own code is kept exactly as written:
#  - every class and member of the app is kept (WebView bridges, Java <-> Kotlin calls, names the tests reflect on),
#  - nothing is renamed, so crash reports and self-test logs keep readable stack traces,
#  - no optimisation passes, so the code that runs is the code the Robolectric tests checked.
-dontobfuscate
-dontoptimize
-keep class com.oneuibook.prism.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable,Exceptions
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
# ONNX Runtime's JNI code looks up its Java classes, fields and methods by name.
-keep class ai.onnxruntime.** { *; }
