# Keep Shizuku AIDL and UserService classes
-keep class com.akku.tracker.shizuku.** { *; }
-keep class com.akku.tracker.data.shizuku.ShizukuShellUserService { *; }
-keep class * implements android.os.IInterface { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod
