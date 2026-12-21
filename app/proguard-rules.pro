# Regras do R8.
#
# O BouncyCastle usa reflexao para escolher provedores e algoritmos.
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**

# kotlinx.serialization: os serializers sao gerados, mas o nome das classes e usado.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**

