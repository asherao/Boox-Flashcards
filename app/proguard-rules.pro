# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class app.handwritingflashcards.**$$serializer { *; }
-keepclassmembers class app.handwritingflashcards.** { *** Companion; }
-keepclasseswithmembers class app.handwritingflashcards.** { kotlinx.serialization.KSerializer serializer(...); }

# Onyx SDK + hidden API bypass (reflection-heavy)
-keep class com.onyx.** { *; }
-keep class org.lsposed.hiddenapibypass.** { *; }
-dontwarn com.onyx.**
