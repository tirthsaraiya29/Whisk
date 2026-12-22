# Whisk ProGuard / R8 Keep Rules

# Keep Kotlinx Serialization DTOs and Serializers
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
    @kotlinx.serialization.SerialName <fields>;
}
-keep class kotlinx.serialization.** { *; }
-keep @kotlinx.serialization.Serializable class * { *; }

# Keep Room Database Entities and DAOs
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep @androidx.room.Database class * { *; }
-dontwarn androidx.room.**

# Keep OkHttp & Network Data Models
-dontwarn okhttp3.**
-dontwarn okio.**

# Keep LiteRT-LM, MediaPipe, and ONNX Runtime Natives and Models
-keep class com.google.ai.edge.** { *; }
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**
-dontwarn kotlin.reflect.**
