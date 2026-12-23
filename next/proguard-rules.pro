# Same careful R8 setting as app/: only unused library code is dropped; the app's own classes stay whole and unrenamed,
# so crash reports keep readable stack traces.
-dontobfuscate
-dontoptimize
-keep class com.oneuibook.siren.next.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable,Exceptions
# ONNX Runtime (lyric video reading): its JNI code looks up its Java classes, fields and methods by name (as app/).
-keep class ai.onnxruntime.** { *; }
# InnerTubeX (YouTube Music signed-in playback, user card 12-13): kept whole like the app's own classes (its models are
# read through kotlinx.serialization). QuackJS, which reads YouTube's player scripts for it, is plain Kotlin called directly.
-keep class com.metrolist.innertubex.** { *; }
# Ktor names logging and JVM-only classes the Android engine never loads.
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
-dontwarn io.ktor.**
# smbj (music servers over SMB, docs/NETWORK_SOURCES_PLAN.md): kept whole like the app's own classes (its event bus,
# mbassador, finds the @Handler methods by reflection). Kerberos/GSS-API is never used on Android (smbj itself skips it
# there); Bouncy Castle names JDK classes Android lacks in parts smbj never calls.
-keep class com.hierynomus.** { *; }
-keep class net.engio.mbassy.** { *; }
-dontwarn org.ietf.jgss.**
-dontwarn javax.security.auth.kerberos.**
-dontwarn com.sun.security.jgss.**
-dontwarn com.ibm.security.jgss.**
-dontwarn org.bouncycastle.**
# (mbassador's optional expression-language filters, never used by smbj)
-dontwarn javax.el.**
# The Rust core (core/): the Kotlin UniFFI writes (com.oneuibook.siren.next.core.ffi, kept above) is called from native code
# and reads JNA's classes, fields and methods by name; JNA's own native part looks its classes up the same way.
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
# (JNA's desktop windows, not on Android)
-dontwarn java.awt.**
