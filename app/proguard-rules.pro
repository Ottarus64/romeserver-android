# Jellyfin-SDK (kotlinx.serialization) und Ktor
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.**
-dontwarn org.slf4j.**
-dontwarn io.ktor.**
-keep,includedescriptorclasses class org.jellyfin.sdk.model.**$$serializer { *; }
-keepclassmembers class org.jellyfin.sdk.model.** { *** Companion; }
-keepclasseswithmembers class org.jellyfin.sdk.model.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class at.romeserver.nativ.**$$serializer { *; }
-keepclassmembers class at.romeserver.nativ.** { *** Companion; }
-keepattributes SourceFile,LineNumberTable

# Eigene Klassen: Namen behalten (lesbare Absturzberichte; kostet kaum Platz)
-keepnames class at.romeserver.nativ.** { *; }
# Ausnahmen behalten (Fehlertexte, z. B. LoginException)
-keep public class * extends java.lang.Exception
# slf4j sucht seine Anbindung über ServiceLoader (slf4j-timber) – wie in der bisherigen App
-keep class * implements org.slf4j.spi.SLF4JServiceProvider { *; }
-keep class org.slf4j.impl.** { *; }
# Ktor: Engine wird über ServiceLoader gefunden
-keep class * implements io.ktor.client.HttpClientEngineContainer { *; }
-dontwarn java.lang.management.**
# FFmpeg-Decoder: wird von Media3 per Reflexion geladen, spricht über JNI
-keep class androidx.media3.decoder.ffmpeg.** { *; }
-keepclasseswithmembernames class * { native <methods>; }
