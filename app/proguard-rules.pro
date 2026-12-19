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

# Optional transitives referenced by the Onyx SDK but not shipped/needed
-dontwarn retrofit2.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn com.tencent.mmkv.**
-dontwarn io.reactivex.**
-dontwarn org.greenrobot.eventbus.**
-dontwarn com.alibaba.fastjson2.**
-dontwarn org.joda.time.**
-dontwarn net.lingala.zip4j.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.**
-dontwarn com.google.errorprone.annotations.**
