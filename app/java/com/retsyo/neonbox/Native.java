package com.retsyo.neonbox;

import android.view.Surface;

/** Bridge to libneonbox.so. */
final class Native {
    interface Listener { void onEngineEvent(String type, String data); }
    static volatile Listener listener;
    static { System.loadLibrary("neonbox"); }
    /** Called from the emulation thread. */
    static void onEvent(String type, String data) { Listener l = listener; if (l != null) l.onEngineEvent(type, data); }

    static native void start(String[] keyValues);
    static native void surface(Surface s, int w, int h);
    static native void button(int port, int id, boolean down);
    static native void axis(int port, int stick, float x, float y);
    static native void pointer(float x, float y, boolean down);
    static native void pause(boolean p);
    static native void fast(int mult);
    static native void rewind(boolean on);
    static native void stop();
    static native void option(String key, String value);
    static native void view(int filter, int aspect, float portraitTop);
    /** cmd: save, load, reset, disc, options, discs. The answer comes back as an event of the same name. */
    static native void command(String cmd, String arg);
    /** Puts the heavy threads of the Switch engine on the fast cores. Call again now and then: threads start later, and Android undoes it when the app comes back; returns how many are there. */
    static native int pinHot();
    /** Holds an Adreno GPU at its top clock, or lets it go. */
    static native void gpuTurbo(boolean on);
    /** Writes out what every log file of this process still holds back in memory. */
    static native void flushLogs();
    private Native() {}
}
