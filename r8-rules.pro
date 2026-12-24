# 仅裁剪未使用的 kotlin-stdlib 体积，保留全部模块类与星河岛 SDK 不混淆不改名
-dontobfuscate
-dontoptimize
-keepattributes Signature,InnerClasses,EnclosingMethod,Exceptions,SourceFile,LineNumberTable

-keep class com.hoshinocapsule.** { *; }
-keep class com.astraisland.protocol.** { *; }

-dontwarn kotlin.**
-dontwarn org.jetbrains.annotations.**
