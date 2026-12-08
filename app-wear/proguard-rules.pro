# Keep readable stacktraces for Play Console crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep Wear OS Tiles, Complications, and Data Layer callbacks
-keep class com.google.android.gms.wearable.** { *; }
-keep class androidx.wear.tiles.** { *; }
-keep class androidx.wear.watchface.complications.** { *; }
-dontwarn com.google.android.gms.**
