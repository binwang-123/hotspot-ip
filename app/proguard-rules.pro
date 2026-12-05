# 保留通过反射调用的隐藏 API 相关类，避免混淆导致 NoSuchMethodException
-keep class android.net.wifi.** { *; }
-keep class com.example.hotspotip.** { *; }
