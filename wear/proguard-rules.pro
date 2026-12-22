# As next/: only unused library code is dropped; the app's own classes stay whole and unrenamed.
-dontobfuscate
-keep class com.oneuibook.siren.next.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable,Exceptions
