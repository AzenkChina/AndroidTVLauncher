# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in /Users/wangshichang/Library/Android/sdk/tools/proguard/proguard-android.txt
# You can edit the include path and change the proguardFiles
# directive in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# 布局 activity_main.xml 里通过类名引用了 BrowseFragment，
# 开启 minifyEnabled 后必须保名，否则反射 inflate 会失败。
-keep class android.support.v17.leanback.app.BrowseFragment { *; }
