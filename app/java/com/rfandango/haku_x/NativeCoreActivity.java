package com.rfandango.haku_x;

import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.*;
import com.retsyo.neonbox.XboxScreen;
import org.libsdl.xbx.SDLActivity;

/** Hosts libhakuxcore.so (hakuX, GPL-3.0-or-later). The library fixes this class's name and its native functions; everything on top of the picture is Neon Box's own game screen. */
public class NativeCoreActivity extends SDLActivity {
    private XboxScreen screen;

    @Override protected String[] getLibraries() { return new String[] {"SDL3", "hakuxcore"}; }
    @Override protected String[] getArguments() { return screen.arguments(); }
    @Override protected void onCreate(Bundle b) { screen = new XboxScreen(this); if (!screen.open()) { screen = null; android.os.Process.killProcess(android.os.Process.myPid()); return; } super.onCreate(b); if (mSurface == null || mLayout == null) { screen.failed(); return; } screen.show(mSurface, mLayout); }
    @Override protected void onResume() { super.onResume(); if (screen != null) screen.resume(); }
    @Override protected void onPause() { if (screen != null) screen.pause(); super.onPause(); }
    @Override protected void onDestroy() { if (screen != null) screen.destroy(); super.onDestroy(); }
    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (screen != null) screen.focus(f); }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); if (screen != null) screen.config(); }
    @Override public void onBackPressed() { if (screen != null) screen.back(); }
    @Override public boolean dispatchKeyEvent(KeyEvent e) { return (screen != null && screen.key(e)) || super.dispatchKeyEvent(e); }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) { return (screen != null && screen.motion(e)) || super.dispatchGenericMotionEvent(e); }
    /** Starts the engine again in a fresh process: a saved state, or the next part of a game that swaps its own program. */
    public void again(String key, String value) { screen.again(key, value); }

    public static native float[] nativeGetFrameStats();
    public static native String nativeGetFatal();
    public static native int nativeGetFatalKind();
    public static native boolean nativeGetRelaunch();
    public static native boolean nativeGetQuit();
    public static native boolean nativeGetFrameShown();
    public static native int[] nativeGetShaderBuild();
    public static native void nativeSetPads(int mask);
    public static native void nativeSetPad(int player, int buttons, long analog, int lx, int ly, int rx, int ry);
    public static native int nativeGetRumble(int player);
    public static native void nativeSetPaused(boolean paused);
    public static native String nativeSaveState(String path);
    public static native String nativeStateCheck(String path);
    public static native boolean nativeStatesAvailable();
}
