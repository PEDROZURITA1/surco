# Surco guarda buena parte de su estado como JSON con Gson y esos archivos se
# intercambian entre versiones y dispositivos: los nombres de clase y de campo
# de los modelos serializados no pueden cambiar con la ofuscación.
-keep class com.pedro.surco.data.** { *; }
-keep class com.pedro.surco.playback.EqSettings { *; }
-keep class com.pedro.surco.playback.EqFilter { *; }
-keep class com.pedro.surco.playback.EqFilterType { *; }
-keep class com.pedro.surco.playback.ReplayGainSettings { *; }
-keep class com.pedro.surco.playback.FxSettings { *; }
-keep class com.pedro.surco.playback.ReplayGainMode { *; }
-keep class com.pedro.surco.playback.EqBackup { *; }
-keep class com.pedro.surco.playback.FxBackup { *; }

# Gson lee campos por reflexión en tipos genéricos.
-keepattributes Signature
-keepattributes *Annotation*

# Media3 y Compose ya traen reglas de consumidor en sus AAR; esto solo cubre
# avisos conocidos sin cerrar la puerta a optimizaciones del resto.
-dontwarn org.xmlpull.v1.**
-dontwarn org.xbill.DNS.**
-dontwarn javax.media.**
-dontwarn com.google.android.gms.**
