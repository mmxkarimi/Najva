# Add project specific ProGuard / R8 rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.kts.

# Preserve line numbers for deobfuscation with mapping.txt without exposing source filenames.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep AboutLibraries entity models used when loading R.raw.aboutlibraries.
-keep class com.mikepenz.aboutlibraries.entity.** { *; }

# Keep NajvaViewModel's Application constructor used reflectively by AndroidViewModelFactory.
-keep class ir.mmxkarimi.najva.ui.NajvaViewModel {
    public <init>(android.app.Application);
}

# Keep JNI native methods in TinyAsrNative (loaded from libtinyasr.so).
-keep class ir.mmxkarimi.najva.asr.TinyAsrNative {
    native <methods>;
}
