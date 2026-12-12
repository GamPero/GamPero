# El código usa solo APIs del framework; R8 reduce el tamaño del stdlib de Kotlin.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable
-dontwarn kotlin.**
-dontwarn org.jetbrains.annotations.**
