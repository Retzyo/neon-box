package com.retsyo.neonbox;

import android.app.Activity;
import android.view.Surface;
import org.json.*;
import java.io.*;
import java.util.*;

/**
 * One console engine, seen from the game screen. Every console, from the NES to the PlayStation 3, is driven through this,
 * so they all share the same picture, touch controls, controllers and menu.
 */
abstract class Engine {
    /** What the running engine can do. The game menu only shows what is listed here. */
    static final String STATES = "states", AUTOSAVE = "autosave", FAST = "fast", FILTER = "filter", ASPECT = "aspect", RESET = "reset", REWIND = "rewind", TRIGGERS = "triggers", KEEP = "keep", REPORT = "report";
    volatile Native.Listener out; Activity act; Store store; File dir;
    /** Things sent before the engine is ready are fine: every engine keeps what it needs until then. */
    abstract boolean can(String what);
    /** Blocks until the game is starting. Runs off the UI thread. */
    abstract void start(LinkedHashMap<String, String> kv) throws Exception;
    abstract void surface(Surface s, int w, int h);
    abstract void pause(boolean p);
    abstract void button(int port, int id, boolean down);
    /** stick 0 left, 1 right, 2 the analog triggers (x left, y right). */
    abstract void axis(int port, int stick, float x, float y);
    abstract void stop();
    void pointer(float x, float y, boolean down) {}
    void fast(int mult) {}
    void rewind(boolean on) {}
    void option(String key, String value) {}
    void view(int filter, int aspect, float top) {}
    void command(String cmd, String arg) {}
    void text(String s) {}

    final void send(String type, String data) { Native.Listener l = out; if (l != null) l.onEngineEvent(type, data); }

    static Engine of(String kind) { return kind.equals("ps2") ? new Ps2() : kind.equals("ps3") ? new Ps3() : kind.equals("wiiu") ? new WiiU() : kind.equals("xbox") ? new Xbox() : kind.equals("switch") ? new Switch() : new Libretro(); }

    /** Commands for the big engines go through one thread, in order, so saving never overlaps pausing or closing. */
    private Thread worker; private final java.util.concurrent.LinkedBlockingQueue<Runnable> jobs = new java.util.concurrent.LinkedBlockingQueue<Runnable>();
    final synchronized void later(Runnable r) { if (worker == null) { worker = new Thread("engine-jobs") { @Override public void run() { while (true) try { jobs.take().run(); } catch (InterruptedException e) { return; } catch (Throwable t) { android.util.Log.e("NeonBox", "engine job", t); } } }; worker.setDaemon(true); worker.start(); } jobs.add(r); }

    /** Calls tick() about once a second while the game runs. */
    private volatile boolean ticking;
    final void startTicks() { if (ticking) return; ticking = true; Thread t = new Thread("engine-stats") { @Override public void run() { while (ticking) { try { Thread.sleep(1000); } catch (InterruptedException e) { return; } try { tick(); } catch (Throwable x) { android.util.Log.w("NeonBox", "stats", x); } } } }; t.setDaemon(true); t.start(); }
    final void stopTicks() { ticking = false; }
    void tick() {}
    final void stats(double fps, double target, double busy) { send("stats", String.format(Locale.US, "%.2f,%.2f,%.1f", fps, target, busy)); }

    /** Rumble motors are polled for the engines that do not call back. */
    private volatile boolean polling; private final int[] lastRumble = new int[4];
    int rumbleOf(int port) { return 0; }                                                       // large << 8 | small, each 0..255
    final void startRumble() { if (polling) return; polling = true; Thread t = new Thread("engine-rumble") { @Override public void run() { while (polling) { try { Thread.sleep(50); for (int p = 0; p < 4; p++) { int v = rumbleOf(p); if (v != lastRumble[p]) { lastRumble[p] = v; send("rumble", p + "," + ((v >> 8 & 255) << 8) + "," + ((v & 255) << 8)); } } } catch (Throwable x) { return; } } } }; t.setDaemon(true); t.start(); }
    final void stopRumble() { polling = false; }

    /** Another one for every installed version of the app. */
    static String version(android.content.Context c) { try { return String.valueOf(c.getPackageManager().getPackageInfo(c.getPackageName(), 0).lastUpdateTime); } catch (Exception e) { return "?"; } }
    /** Copies an asset folder once per app version. Returns the folder. */
    static File assets(android.content.Context c, String from, File to) throws IOException {
        String v = version(c); File mark = new File(to, "." + from.replace('/', '_') + ".done"); if (v.equals(Util.read(mark))) return to; copyAssets(c, from, to); Util.write(mark, v); return to; }
    private static void copyAssets(android.content.Context c, String from, File to) throws IOException { String[] l = c.getAssets().list(from); if (l == null || l.length == 0) { InputStream in = c.getAssets().open(from); try { to.getParentFile().mkdirs(); File t = new File(to.getPath() + ".part"); OutputStream o = new FileOutputStream(t); try { Util.copy(in, o); } finally { o.close(); } if (!t.renameTo(to)) throw new IOException("write"); } finally { in.close(); } return; } to.mkdirs(); for (String n : l) copyAssets(c, from + "/" + n, new File(to, n)); }
    /** The helper libraries that load a custom GPU driver. Each engine brings its own build of them, so each gets its own folder. */
    static File hooks(android.content.Context c, String id) throws IOException { return assets(c, "hooks/" + id, new File(c.getFilesDir(), "hooks/" + id)); }

    /** One row of the "Engine options" page. choices: value, label, value, label... */
    static JSONObject row(String key, String name, String cur, String... choices) { try { JSONArray o = new JSONArray(); for (int i = 0; i < choices.length; i += 2) o.put(new JSONArray().put(choices[i]).put(choices[i + 1])); return new JSONObject().put("k", key).put("n", name).put("c", "").put("v", cur).put("o", o); } catch (JSONException e) { return new JSONObject(); } }
    static String get(Map<String, String> kv, String k, String d) { String v = kv.get(k); return v == null || v.isEmpty() ? d : v; }
    static String[] onOff() { return new String[] {"0", T.s("off"), "1", T.s("on")}; }

    /** The consoles built into libneonbox.so (libretro cores). */
    static final class Libretro extends Engine {
        @Override boolean can(String w) { return !w.equals(TRIGGERS); }
        @Override void start(LinkedHashMap<String, String> kv) { Native.listener = out; String[] a = new String[kv.size() * 2]; int i = 0; for (Map.Entry<String, String> e : kv.entrySet()) { a[i++] = e.getKey(); a[i++] = e.getValue(); } Native.start(a); }
        @Override void surface(Surface s, int w, int h) { Native.surface(s, w, h); }
        @Override void pause(boolean p) { Native.pause(p); }
        @Override void button(int port, int id, boolean d) { Native.button(port, id, d); }
        @Override void axis(int port, int stick, float x, float y) { Native.axis(port, stick, x, y); }
        @Override void pointer(float x, float y, boolean d) { Native.pointer(x, y, d); }
        @Override void fast(int m) { Native.fast(m); }
        @Override void rewind(boolean on) { Native.rewind(on); }
        @Override void option(String k, String v) { Native.option(k, v); }
        @Override void view(int f, int a, float t) { Native.view(f, a, t); }
        @Override void command(String c, String a) { Native.command(c, a); }
        @Override void stop() { Native.stop(); }
    }
}
