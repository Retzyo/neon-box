package org.yuzu.yuzu_emu.utils;

public final class NativeConfig {
    public static native void initializeGlobalConfig();
    public static native void setBoolean(String key, boolean value);
    /** Empty when this engine has no such setting; it also writes a line about that to its log. */
    public static native String getDefaultToString(String key);
    public static native void setString(String key, String value);
    public static native void setInt(String key, int value);
}
