package com.retsyo.neonbox;

import android.os.ParcelFileDescriptor;
import android.view.Surface;
import com.armsx3.core.*;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** PlayStation 3, by ARMSX3 (RPCS3). */
final class Ps3 extends Engine {
    private static final int STOPPED = 0; private final ARMSX3 core = ARMSX3.core; private final PadState[] pads = {new PadState(), new PadState(), new PadState(), new PadState()}; private final int[][] sent = new int[4][]; private final CountDownLatch window = new CountDownLatch(1); private volatile boolean stopping, booted, paused, states; private volatile String failed = ""; private Surface current; private long frames = -1, at;

    @Override boolean can(String w) { return w.equals(STATES) && states || w.equals(ASPECT) || w.equals(TRIGGERS); }

    @Override void start(LinkedHashMap<String, String> kv) throws Exception {
        File root = new File(store.root, "ps3"), pup = new File(store.bios, "PS3UPDAT.PUP"), flash = new File(root, "config/dev_flash/vsh/module/vsh.self"); root.mkdirs(); new File(root, ".nomedia").createNewFile(); if (pup.length() < 1 << 20 && !flash.isFile()) throw new IOException("needs_files");
        ARMSX3.load(); if (!core.openLibrary(act.getApplicationInfo().nativeLibraryDir + "/libarmsx3-core.so")) throw new IOException("start"); core.setPrivateCacheDir(act.getCacheDir().getPath()); core.initialize(root.getPath() + "/", "00000001", (android.os.Build.SOC_MANUFACTURER + " " + android.os.Build.SOC_MODEL + " " + android.os.Build.HARDWARE).trim());
        for (int i = 0; i < 2; i++) { final int n = i; Thread t = new Thread(n == 0 ? "ps3-main" : "ps3-compile") { @Override public void run() { if (n == 0) core.startMainThreadProcessor(); else core.processCompilationQueue(); } }; t.setDaemon(true); t.start(); }
        ProgressRepository.out = new ProgressRepository.Out() { @Override public void progress(long id, long v, long max, String m) { if (v < 0) { failed = m == null ? "?" : m; send("progress", ""); } else if (max > 0 && v >= max) send("progress", ""); else send("progress", (m == null || m.isEmpty() ? T.s("preparing") : m) + "|" + (max > 0 ? v * 100 / max : -1)); } };
        if (pup.length() > 1 << 20) { Util.room(root, pup.length() * 3 / 2); send("progress", T.s("ps3_fw") + "|-1"); ParcelFileDescriptor fd = ParcelFileDescriptor.open(pup, ParcelFileDescriptor.MODE_READ_ONLY); boolean ok; try { ok = core.installFw(fd.getFd(), 1); } finally { fd.close(); } send("progress", ""); if (!ok) { full(root); pup.delete(); throw new IOException("fw_bad"); } Util.write(pup, "installed " + FirmwareRepository.version); }
        String rom = kv.get("rom"); if (Util.ext(rom).equals("pkg")) rom = pkg(new File(rom), root);
        String lib = kv.get("driverLib"); if (lib != null && core.supportsCustomDriverLoading()) { if (!core.setCustomDriver(kv.get("driverDir"), lib, hooks(act, "ps3").getPath() + "/")) send("driver_failed", ""); }
        PsTune.games(asset("ps3-games.txt"), new File(root, "config/config_db"), PsTune.chosen(kv)); states = PsTune.states(kv);
        core.settingsBeginBatch(); for (Map.Entry<String, String> e : PsTune.ps3(kv, Device.info(store).optLong("ram")).entrySet()) set(e.getKey(), e.getValue()); set("Video@@Aspect ratio", "\"16:9\""); set("Video@@Stretch To Display Area", get(kv, "aspect", "0").equals("1") ? "true" : "false"); set("System@@Language", quote(Lang.of(T.lang, Lang.PS3))); core.settingsEndBatch();
        core.setGpuTurbo(get(kv, "turbo", "0").equals("1"));
        send("options", new JSONArray().put(row("spu", T.s("o_spu"), get(kv, "opt.spu", "Safe"), "Safe", T.s("o_safe"), "Mega", T.s("o_fast"), "Giga", T.s("o_fastest"))).put(row("limit", T.s("o_limit"), get(kv, "opt.limit", "Auto"), "Auto", T.s("o_auto"), "30", "30", "60", "60", "Off", T.s("off"))).put(row("shader", T.s("o_shaders"), get(kv, "opt.shader", PsTune.SHADER), PsTune.SHADER, T.s("o_sh_light"), PsTune.INTERPRETER, T.s("o_sh_smooth"))).put(row("rsx", T.s("o_rsx"), get(kv, "opt.rsx", "0"), onOff())).put(row("zcull", T.s("o_zcull"), get(kv, "opt.zcull", "0"), onOff())).put(row("wcb", T.s("o_wcb"), get(kv, "opt.wcb", "0"), onOff())).put(row("states", T.s("o_states"), states ? "1" : "0", onOff())).toString());
        send("window", ""); window.await();
        int r = core.boot(rom); if (r != 0 && r != 15) { String[] why = {"", "start", "rejected", "rejected", "rejected", "rejected", "rejected", "ps3_key", "start", "needs_files", "fw_old", "rejected"}; throw new IOException(r < why.length ? why[r] : "start"); }
        booted = true; startRumble(); startTicks(); Thread w = new Thread("ps3-watch") { @Override public void run() { watch(); } }; w.setDaemon(true); w.start(); }
    /** A package is installed once; after that its game starts straight away. */
    private String pkg(File f, File root) throws IOException { File note = new File(root, "pkg/" + Util.key(f.getPath() + f.length()) + ".txt"); String p = Util.read(note); if (p != null && new File(p).exists()) return p; Util.room(root, f.length()); GameRepository.added.clear(); send("progress", T.s("installing") + "|-1"); ParcelFileDescriptor fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY); boolean ok; try { ok = core.install(fd.getFd(), 2); } finally { fd.close(); } send("progress", ""); if (!ok) { full(root); throw new IOException("rejected"); } for (GameInfo g : new ArrayList<GameInfo>(GameRepository.added)) if (g.path != null && !g.path.isEmpty() && new File(g.path).exists() && !g.path.contains("vsh")) { Util.write(note, g.path); return g.path; } throw new IOException("pkg_done"); }
    /** The engine only says that it did not work. There was room before it began, so when there is none now, that was why, and the file is good. */
    private static void full(File root) throws IOException { if (Util.free(root) < 0) throw new IOException("no_space"); }
    private void set(String k, String v) { if (!core.settingsSet(k, v)) android.util.Log.w("NeonBox", "ps3 setting refused: " + k + " = " + v); }
    private String asset(String n) throws IOException { InputStream in = act.getAssets().open(n); try { return new String(Util.all(in), "UTF-8"); } finally { in.close(); } }
    private static String quote(String s) { return JSONObject.quote(s).replace("\\/", "/"); }

    /** Saving a state restarts the game inside the engine, so "stopped" only counts when no restart is coming. */
    private void watch() { int idle = 0; while (true) { try { Thread.sleep(200); } catch (InterruptedException e) { return; } int s = core.getState(); idle = s == STOPPED && !core.isRestartPending() ? idle + 1 : 0; if (idle > (stopping ? 0 : 25)) { stopTicks(); stopRumble(); send("closed", ""); return; } String e = core.takeGameError(); if (e != null && !e.isEmpty()) send("msg", e.length() > 180 ? e.substring(0, 180) : e); } }

    @Override void surface(Surface s, int w, int h) { if (s == null) { if (current != null) core.surfaceEvent(current, 2); current = null; return; } core.surfaceSizeChanged(w, h); boolean first = current == null; current = s; core.surfaceEvent(s, first ? 0 : 1); window.countDown(); }
    @Override void pause(final boolean p) { paused = p; later(new Runnable() { @Override public void run() { if (!booted) return; if (p) core.pause(); else core.resume(); core.setAppBackgrounded(p); } }); }
    private void push(int port) { PadState p = pads[port]; int[] v = p.ps3pressure(); if (!Arrays.equals(v, sent[port])) { sent[port] = v; core.overlayPadPressure(port, v); } core.overlayPadData(port, p.ps3a(), p.ps3b(), PadState.byteOf(p.lx), PadState.byteOf(p.ly), PadState.byteOf(p.rx), PadState.byteOf(p.ry)); }
    @Override void button(int port, int id, boolean d) { if (id > 15) return; pads[port].button(id, d); if (booted) push(port); }
    @Override void axis(int port, int s, float x, float y) { pads[port].axis(s, x, y); if (booted) push(port); }
    @Override int rumbleOf(int port) { return paused ? 0 : core.getPadRumble(port) & 0xFFFF; }
    @Override void view(int f, int a, float t) { set("Video@@Stretch To Display Area", a == 1 ? "true" : "false"); }
    @Override void option(String k, String v) { if (k.equals("scale")) set("Video@@Resolution Scale", v); else if (k.equals("limit")) set("Video@@Frame limit", quote(v)); else if (k.equals("zcull") || k.equals("rsx") || k.equals("wcb") || k.equals("states") || k.equals("spu") || k.equals("shader")) send("msg", T.s("next_start")); }
    @Override void command(final String c, final String a) { if (!booted) return; final File f = new File(a); final int slot; try { slot = Integer.parseInt(Util.stem(f.getName())); } catch (NumberFormatException e) { return; }
        // The engine keeps its states in its own folder; the little file here only marks which slots are used.
        if (c.equals("save")) { core.resume(); send("progress", T.s("saving") + "|-1"); new Thread() { @Override public void run() { boolean ok = core.saveStateToSlot(slot); long t = System.currentTimeMillis(); try { Thread.sleep(1500); while (ok && !stopping && (core.getState() != 3 || !core.hasStateInSlot(slot)) && System.currentTimeMillis() - t < 90000) Thread.sleep(250); } catch (InterruptedException e) { } ok = ok && core.hasStateInSlot(slot); send("progress", ""); if (ok) Util.write(f, "" + System.currentTimeMillis()); send("save", ok ? "1" : "0"); } }.start(); }
        else if (c.equals("load")) later(new Runnable() { @Override public void run() { core.resume(); send("load", core.loadStateFromSlot(slot) ? "1" : "0"); } }); }
    @Override void tick() { if (paused || !booted) return; long n = core.getPresentedFrames(), now = System.nanoTime(); if (frames >= 0 && n >= frames) stats((n - frames) * 1e9 / (now - at), 0, 0); frames = n; at = now; }
    @Override void stop() { stopping = true; if (!booted) { send("closed", ""); return; } later(new Runnable() { @Override public void run() { core.kill(); } }); }
}
