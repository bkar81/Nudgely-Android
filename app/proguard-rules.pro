# Nudgely · © BYK. All Rights Reserved.
-repackageclasses ''
-allowaccessmodification
-renamesourcefileattribute x
-keepattributes !SourceFile,!LineNumberTable

# the voice engine reads these classes and fields by name from native code
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keep class kotlin.jvm.functions.Function1 { *; }
-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.brotli.dec.**
-dontwarn org.objectweb.asm.**
