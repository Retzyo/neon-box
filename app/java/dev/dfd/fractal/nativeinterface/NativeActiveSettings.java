package dev.dfd.fractal.nativeinterface;

public final class NativeActiveSettings {
    public static native void initializeActiveSettings(String user, String config, String data, String cache);
    public static native void setNativeLibDir(String dir);
    public static native void setInternalDir(String dir);
}
