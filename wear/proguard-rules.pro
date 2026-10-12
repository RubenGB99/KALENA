# kotlinx.serialization (the messages with the phone)
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.rubengb.kalena.**$$serializer { *; }
-keepclassmembers class com.rubengb.kalena.** { *** Companion; }
-keepclasseswithmembers class com.rubengb.kalena.** { kotlinx.serialization.KSerializer serializer(...); }
