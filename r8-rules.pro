# 保留所有类名、方法名与行号不混淆（便于商店审核与堆栈排查），仅由 R8 裁剪未引用代码与合并合成类
-dontobfuscate
-keepattributes Signature,InnerClasses,EnclosingMethod,Exceptions,SourceFile,LineNumberTable

-keep public class com.hoshinocapsule.IslandModule { *; }
-keep public class com.hoshinocapsule.MainActivity { *; }
-keep public class com.hoshinocapsule.SettingsActivity { *; }
-keep class com.astraisland.protocol.** { *; }

-dontwarn kotlin.**
-dontwarn org.jetbrains.annotations.**
