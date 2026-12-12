# Preserve source file and line numbers for accurate Google Play crash deobfuscation
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep @Serializable navigation routes and data models for Kotlin Serialization & Navigation Compose
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.AppRoute** { *; }
-keep,includedescriptorclasses class com.example.ai.SubjectAnalysis** { *; }
-keep,includedescriptorclasses class *$$serializer { *; }

# Keep Room database, entities, and DAOs
-keep class com.example.data.** { *; }

# Keep ML Kit & Google Play Services native/JNI entry points
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn org.slf4j.**
-dontwarn javax.annotation.**
