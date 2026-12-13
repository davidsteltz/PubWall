# Preserve line numbers for Play Console crash deobfuscation while allowing R8 full obfuscation
-keepattributes SourceFile,LineNumberTable,RuntimeVisibleAnnotations
-renamesourcefileattribute SourceFile

# Keep only the Firestore document models deserialized via reflection
-keep class com.example.data.UserProfile { *; }
-keep class com.example.data.WallStroke { *; }
-keep class com.example.data.SavedCorner { *; }
-keep class com.example.data.WallAdmire { *; }
-keep class com.example.data.WallReportItem { *; }
-keep class com.example.data.StaffMember { *; }
-keep class com.example.data.PrivateStudio { *; }
-keep class com.example.data.StudioInviteInfo { *; }
