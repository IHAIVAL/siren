# Same careful R8 setting as app/: only unused library code is dropped; the app's own classes stay whole and unrenamed,
# so crash reports keep readable stack traces.
-dontobfuscate
-dontoptimize
-keep class com.oneuibook.siren.next.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable,Exceptions
# ONNX Runtime (lyric video reading): its JNI code looks up its Java classes, fields and methods by name (as app/).
-keep class ai.onnxruntime.** { *; }
