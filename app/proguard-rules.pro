# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Line numbers in release stack traces. The mapping file (build/outputs/mapping/release/mapping.txt) turns
# them back into names; an app bundle carries it to Play for its crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# The holders of listeners whose interfaces are newer than minSdk (see ThermalStatusWatch). Left to itself
# R8 puts such a holder's listener straight into the lambdas that capture the holder, and casts it to the
# listener's class there, which older Androids can't load: 3.1 crashed Android 8 and 9 that way. Kept,
# a holder stays a class of its own. scripts/check_release_dex.py checks a release build for such casts.
-keep,allowobfuscation class com.onthecrow.wallper.core.engine.ThermalStatusWatch { *; }
-keep,allowobfuscation class com.onthecrow.wallper.core.engine.impl.ColorsWatch { *; }
