# Aturan tambahan R8 untuk SuperDex (WebView tidak memakai JavaScript interface kustom).
-keepclassmembers class * extends android.webkit.WebViewClient { *; }
