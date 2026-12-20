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

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# Keep Firestore data models from R8/ProGuard stripping
-keep class com.example.data.OwnerProfile { *; }
-keep class com.example.data.MemoryItem { *; }
-keep class com.example.data.AssistantTaskItem { *; }
-keep class com.example.data.ConversationThread { *; }
-keep class com.example.data.SavedTurn { *; }

