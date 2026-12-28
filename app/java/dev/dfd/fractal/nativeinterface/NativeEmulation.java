package dev.dfd.fractal.nativeinterface;

import android.view.Surface;

/** The functions of libCemuAndroid.so (Fractal, MPL-2.0, based on Cemu) that Neon Box uses. The names are fixed by the library. */
public final class NativeEmulation {
    public static native void setDPI(float dpi);
    public static native void initializeEmulation();
    public static native void setSurfaceSize(int width, int height, boolean main);
    public static native void setSurface(Surface surface, boolean main);
    public static native void initializeSurface(boolean main);
    public static native void initializeRenderer();
    public static native void initializeSystems();
    public static native int prepareTitle(String path);
    public static native void launchTitle();
    public static native void pauseTitle();
    public static native void resumeTitle();
    public static native double getFps();
    public static native void setReplaceTVWithPadView(boolean swapped);
    public static native boolean supportsLoadingCustomDriver();
}
