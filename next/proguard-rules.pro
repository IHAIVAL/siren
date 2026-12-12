# Same careful R8 setting as app/: only unused library code is dropped; the app's own classes stay whole and unrenamed,
# so crash reports keep readable stack traces.
-dontobfuscate
-dontoptimize
-keep class com.oneuibook.siren.next.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable,Exceptions
# ONNX Runtime (lyric video reading): its JNI code looks up its Java classes, fields and methods by name (as app/).
-keep class ai.onnxruntime.** { *; }
# InnerTubeX (YouTube Music signed-in playback, user card 12-13): kept whole like the app's own classes (its models are
# read through kotlinx.serialization and its cipher runs scripts through QuickJS's JNI, whose own rules come with it).
-keep class com.metrolist.innertubex.** { *; }
# Ktor names logging and JVM-only classes the Android engine never loads.
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
-dontwarn io.ktor.**
