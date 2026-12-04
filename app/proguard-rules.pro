# CAP0 release keeps (only used if minification is enabled)
-keep class com.google.android.filament.** { *; }
-keep class com.google.ai.client.generativeai.** { *; }
-keep class io.ktor.** { *; }
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-keepattributes *Annotation*, InnerClasses, Signature
