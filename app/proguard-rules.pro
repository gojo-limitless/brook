# Keep Sherpa-ONNX JNI classes & native bridges intact under R8 minification
-keep class com.k2fsa.sherpa.onnx.** { *; }

# Keep Brook entry points and Android services
-keep class com.local.brook.MainActivity { *; }
-keep class com.local.brook.FloatingBubbleService { *; }
-keep class com.local.brook.BrookAccessibilityService { *; }
