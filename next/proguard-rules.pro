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
# The Rust core (core/): the Kotlin UniFFI writes (com.oneuibook.siren.next.core.ffi, kept above) is called from native code
# and reads JNA's classes, fields and methods by name; JNA's own native part looks its classes up the same way.
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
# (JNA's desktop windows, not on Android)
-dontwarn java.awt.**
