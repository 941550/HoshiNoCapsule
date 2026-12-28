# 保留类名、方法名与行号不混淆（便于日志与堆栈排查），由 R8 按实际引用裁剪未使用的 SDK 模型类与标准库
-dontobfuscate
-keepattributes Signature,InnerClasses,EnclosingMethod,Exceptions,SourceFile,LineNumberTable

-keep public class com.hoshinocapsule.IslandModule { *; }
-keep public class com.hoshinocapsule.MainActivity { *; }
-keep public class com.hoshinocapsule.SettingsActivity { *; }
-keep interface com.astraisland.protocol.IIsland* { *; }
-keep class com.astraisland.sdk.IslandClient { *; }

-dontwarn kotlin.**
-dontwarn org.jetbrains.annotations.**
