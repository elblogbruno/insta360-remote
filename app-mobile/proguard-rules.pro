# Keep readable stacktraces for Play Console crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep Wear OS Data Layer & Play Services callbacks
-keep class com.google.android.gms.wearable.** { *; }
-dontwarn com.google.android.gms.**

# Keep Room entities and DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface * { *; }
