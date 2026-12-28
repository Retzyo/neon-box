package dev.dfd.fractal.nativeinterface;

public final class NativeSettings {
    public static native void saveSettings();
    public static native void setAsyncShaderCompile(boolean v);
    public static native void setPlayBootSound(boolean v);
    public static native void setVsyncMode(int v);
    public static native void setFullscreenScaling(int v);
    public static native void setUpscalingFilter(int v);
    public static native void setAudioDeviceEnabled(boolean enabled, boolean tv);
    public static native void setAudioDeviceVolume(int volume, boolean tv);
    public static native void setConsoleLanguage(int v);
    public static native void setCustomDriverPath(String path);
}
