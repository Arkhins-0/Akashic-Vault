# Bouncy Castle Argon2 is reached directly, no reflection; keep only what is used.
-dontwarn org.bouncycastle.**
-keepclassmembers class com.arkhins.akashic.** { *** Companion; }
-keepclasseswithmembers class com.arkhins.akashic.** { kotlinx.serialization.KSerializer serializer(...); }

# The PKCS12 reader goes through Bouncy Castle's JCA provider, which loads its algorithm classes
# by name. Keep the provider packages (not the whole library) so release builds can open .p12 files.
-keep class org.bouncycastle.jce.provider.** { *; }
-keep class org.bouncycastle.jcajce.provider.** { *; }
-keep class org.bouncycastle.pqc.jcajce.provider.** { *; }

# JJ2000 opens the Aadhaar QR's JPEG 2000 photo. Its viewer and command-line parts use AWT, which
# Android lacks and the app never calls; keep the decoder itself whole.
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn jj2000.disp.**
-dontwarn java.applet.**
-keep class jj2000.j2k.** { *; }
-keep class colorspace.** { *; }
-keep class icc.** { *; }
