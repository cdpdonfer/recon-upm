# kotlinx.serialization: conserva los serializadores generados de los mensajes de red y del estado.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers @kotlinx.serialization.Serializable class com.rebufo.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.rebufo.**$$serializer { *; }
-keepclassmembers class com.rebufo.** {
    *** Companion;
}
