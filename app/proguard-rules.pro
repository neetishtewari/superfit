# Room library rules
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Kotlin serialization rules
-keepclassmembers class * {
    *** Companion;
}
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# WorkManager creates the input merger of every one-off job by reflection. Without this, R8 removes
# the constructor and each OneTimeWorkRequest fails in release ("Could not create Input Merger"),
# which left the widget loading forever and stopped the daily reminder.
-keep class * extends androidx.work.InputMerger { <init>(); }

# Play install referrer (InviteReferrer): binds to the Play Store's AIDL service; keep it whole so
# R8 can't break the binder classes in the minified build.
-keep class com.android.installreferrer.** { *; }
-keep class com.google.android.finsky.externalreferrer.** { *; }

# R8 renames EdgeToEdge.enable in the Play build. Play Console's "edge-to-edge" notice appears to come
# from scanning the uploaded app for that call, so keep its name for Play to find. Harmless if not.
-keep class androidx.activity.EdgeToEdge { public static void enable(...); }
