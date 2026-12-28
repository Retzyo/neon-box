package kr.co.iefriends.pcsx2;

import android.content.Context;
import android.view.Surface;
import java.io.File;

/** The functions of libemucore.so (ARMSX2, GPL-3.0) that Neon Box uses. The names are fixed by the library. */
public class NativeApp {
    public interface Out { void rumble(int pad, int large, int small); }
    public static volatile Out out; private static Context ctx;
    public static void load(Context c, boolean v82) { ctx = c.getApplicationContext(); System.loadLibrary(v82 ? "emucore" : "emucore80"); }
    public static Context getContext() { return ctx; }

    public static native void initialize(String path, String biosFolder, String privateDir, int apiVer);
    public static native String missingCpuFeature();
    public static native void setSetting(String section, String key, String type, String value);
    public static native void commitSettings();
    public static native void setCustomVulkanDriver(String driverDir, String driverName, String redirectDir, String hookLibDir);
    public static native void renderVulkan();
    public static native void renderOpenGL();
    public static native void renderSoftware();
    public static native void renderUpscalemultiplier(float value);
    public static native void setAspectRatio(int type);
    public static native void setFrameSkip(int skip);
    public static native void speedhackLimitermode(int mode, int turboMultiplier, boolean fastForwardRequested);
    public static native void speedhackEecycleskip(int value);
    public static native void setPortraitRenderTop(boolean top);
    public static native void setAudioMuted(boolean muted);
    public static native void setDisplayRefreshRate(float hz);
    public static native void setPadVibration(boolean on);
    public static native void setPadButtonForPort(int port, int index, int range, boolean pressed);
    public static native void enablePad2();
    public static native void resetKeyStatus();
    public static native boolean createMemoryCard(String name, int type, int fileType);
    public static native boolean isMemoryCard(String name);
    public static native void onNativeSurfaceCreated();
    public static native void onNativeSurfaceChanged(Surface surface, int w, int h);
    public static native void onNativeSurfaceDestroyed();
    public static native boolean runVMThread(String path);
    public static native String getLastBootError();
    public static native int getLastBootResult();
    public static native void pause();
    public static native void resume();
    public static native void shutdown();
    public static native boolean hasActiveVM();
    public static native float getVPS();
    public static native float getNominalFrameRate();
    public static native float getCpuThreadUsage();
    public static native float getGsThreadUsage();
    public static native float getGpuUsage();
    public static native boolean saveStateToPath(String path);
    public static native int loadStateFromFile(String path);
    public static native String getGamePathSlot(int slot);

    // ---- called by the library ----
    public static void vmSetPaused(boolean paused) {}
    public static void onPadRumble(int pad, int large, int small) { Out o = out; if (o != null) o.rumble(pad, large, small); }
    public static void playSound(String path) {}
    public static void onDiscProgramStarted(String elf) {}
    public static void onStateLoaded() {}
    public static void onAutoTuneCommitted(String serial, String section, String key, String value) {}
    public static void onAutoTuneDisplayScale(int value) {}
    public static void onEyeToyCameraWanted() {}
    public static String[] findSiblingChds(String uri) { return new String[0]; }
    public static int openContentUri(String uri) { try { android.os.ParcelFileDescriptor p = ctx.getContentResolver().openFileDescriptor(android.net.Uri.parse(uri), "r"); return p == null ? -1 : p.detachFd(); } catch (Exception e) { return -1; } }
    public static boolean createDirectoryPath(String path) { File d = new File(path); return d.isDirectory() || d.mkdirs() || d.isDirectory(); }
    public static boolean createFilePath(String path) { try { File f = new File(path); if (f.isFile()) return true; File p = f.getParentFile(); if (p != null) p.mkdirs(); return f.createNewFile() || f.isFile(); } catch (java.io.IOException e) { return false; } }
}
