# Shizuku's shell entry point is reached reflectively; do not let R8 remove or rename it.
-keep class rikka.shizuku.Shizuku { *; }

# Kotlin
-keep class kotlin.Metadata { *; }
-keepclassmembers class **$WhenMappings { <fields>; }

# Preserve source file names and line numbers for crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
