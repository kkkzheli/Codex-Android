# © 2026 kkkzheli — Codex for Android (kkkzheli)
# kkkzheli Codex-Android release rules
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions

# kotlinx.serialization generated serializers
-keepclassmembers class **$$serializer { *; }
-keep,includedescriptorclasses class com.kkkzheli.codexandroid.**$$serializer { *; }
-keepclasseswithmembers class com.kkkzheli.codexandroid.** {
    kotlinx.serialization.KSerializer serializer(...);
}
