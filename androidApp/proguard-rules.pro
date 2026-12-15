# Bouncy Castle Argon2 is reached directly, no reflection; keep only what is used.
-dontwarn org.bouncycastle.**
-keepclassmembers class com.arkhins.akashic.** { *** Companion; }
-keepclasseswithmembers class com.arkhins.akashic.** { kotlinx.serialization.KSerializer serializer(...); }

# The PKCS12 reader goes through Bouncy Castle's JCA provider, which loads its algorithm classes
# by name. Keep the provider packages (not the whole library) so release builds can open .p12 files.
-keep class org.bouncycastle.jce.provider.** { *; }
-keep class org.bouncycastle.jcajce.provider.** { *; }
-keep class org.bouncycastle.pqc.jcajce.provider.** { *; }
