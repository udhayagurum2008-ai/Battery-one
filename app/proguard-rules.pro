# Battery Guard ProGuard / R8 rules

# Preserve line numbers for readable crash diagnostics without exposing original file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Room database generated implementations and entities.
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep @androidx.room.Entity class * { *; }
-keepclassmembers class * {
    @androidx.room.* <methods>;
}

# Preserve enums used via name/valueOf in Room & SharedPreferences.
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
