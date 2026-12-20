# Keep JNI entry points called from native code / resolved by symbol name.
-keep class com.savedex.core.pkhexbridge.NativeBridge {
    native <methods>;
}
