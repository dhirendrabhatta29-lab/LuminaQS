-dontobfuscate
-dontoptimize
-dontpreverify
-dontwarn **

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

-keep class dev.luminaqs.** { *; }
-keep class dev.colorcc.** { *; }
-keep class io.github.libxposed.** { *; }
-keep class com.kyant.** { *; }
