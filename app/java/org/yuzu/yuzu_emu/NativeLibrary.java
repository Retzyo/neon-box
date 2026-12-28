package org.yuzu.yuzu_emu;

import android.view.Surface;
import java.io.File;

/** The functions of libyuzu-android.so (Eden, GPL-3.0) that Neon Box uses. The names are fixed by the library. */
public final class NativeLibrary {
    public interface Out { void started(); void stopped(int result); void failed(int result); void program(int index); }
    public static volatile Out out;
    public static native void setAppDirectory(String dir);
    public static native void initializeSystem(boolean reload);
    public static native void initializeGpuDriver(String hookLibDir, String driverDir, String driverName, String redirectDir);
    public static native void reloadProfiles();
    public static native boolean reloadKeys();
    public static native boolean areKeysPresent();
    public static native boolean isFirmwareAvailable();
    public static native boolean gameRequiresFirmware(String programId);
    public static native boolean firmwareNeedsNewerKeys();        // only in the newer engine
    public static native String firmwareVersion();
    public static native void addFileToFilesystemProvider(String path);
    public static native void clearFilesystemProvider();
    public static native void applySettings();
    public static native void surfaceChanged(Surface s);
    public static native void run(String path, int programIndex, boolean frontendInitiated);
    public static native void stopEmulation();
    public static native void pauseEmulation();
    public static native void unpauseEmulation();
    public static native double[] getPerfStats();
    public static native int getShadersBuilding();
    public static native void setTurboSpeedLimit(boolean on);
    public static native void submitInlineKeyboardText(String text);
    public static native void submitInlineKeyboardInput(int key);
    public static native void playTimeManagerInit();

    /** Only filled by the engine's update check, which Neon Box never starts. */
    public static final class UpdateResult { public String tag, title, body, url; public java.util.List<String> assets; public UpdateResult() {} public void setTag(String s) {} public void setTitle(String s) {} public void setBody(String s) {} public void setUrl(String s) {} public void addAsset(String s) {} }

    // ---- called by the library ----
    public static void onEmulationStarted() { Out o = out; if (o != null) o.started(); }
    public static void onEmulationStopped(int status) { Out o = out; if (o != null) o.stopped(status); }
    public static void exitEmulationActivity(int result) { Out o = out; if (o != null) o.failed(result); }
    public static void onProgramChanged(int index) { Out o = out; if (o != null) o.program(index); }
    public static void addNetPlayMessage(int type, String text) {}
    public static void clearChat() {}
    public static void openExternalUrl(String url) {}
    public static int openContentUri(String path, String mode) { return -1; }
    public static long getSize(String path) { return new File(path).length(); }
    public static boolean exists(String path) { return new File(path).exists(); }
    public static boolean isDirectory(String path) { return new File(path).isDirectory(); }
    public static boolean copyFileToStorage(String from, String to) { return false; }
    public static String getParentDirectory(String path) { String p = new File(path).getParent(); return p == null ? "" : p; }
    public static String getFilename(String path) { return new File(path).getName(); }
    public static String getFileExtension(String path) { int i = path.lastIndexOf('.'); return i < 0 ? "" : path.substring(i + 1); }
}
