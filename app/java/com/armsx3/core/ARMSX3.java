package com.armsx3.core;

import android.view.Surface;

/** The functions of libarmsx3-jni.so (ARMSX3, GPL-2.0, based on RPCS3) that Neon Box uses. The names are fixed by the library. */
public class ARMSX3 {
    public static final ARMSX3 core = new ARMSX3();
    public static void load() { System.loadLibrary("armsx3-jni"); }
    private ARMSX3() {}
    public native boolean openLibrary(String path);
    public native void setPrivateCacheDir(String dir);
    public native boolean initialize(String rootDir, String user, String socInfo);
    public native boolean installFw(int fd, long progressId);
    public native boolean install(int fd, long progressId);
    public native int boot(String path);
    public native boolean surfaceEvent(Surface surface, int event);
    public native void surfaceSizeChanged(int width, int height);
    public native boolean processCompilationQueue();
    public native boolean startMainThreadProcessor();
    public native boolean overlayPadData(int port, int digital1, int digital2, int lx, int ly, int rx, int ry);
    public native boolean overlayPadPressure(int port, int[] values);
    public native int getPadRumble(int port);
    public native String settingsGet(String path);
    public native boolean settingsSet(String path, String value);
    public native void settingsBeginBatch();
    public native void settingsEndBatch();
    public native int getState();
    public native boolean isRestartPending();
    public native void kill();
    public native void pause();
    public native void resume();
    public native void setAppBackgrounded(boolean backgrounded);
    public native boolean supportsCustomDriverLoading();
    public native boolean setCustomDriver(String path, String libraryName, String hookDir);
    public native void setGpuTurbo(boolean on);
    public native long getPresentedFrames();
    public native String takeGameError();
    public native boolean saveStateToSlot(int slot);
    public native boolean loadStateFromSlot(int slot);
    public native boolean hasStateInSlot(int slot);
}
