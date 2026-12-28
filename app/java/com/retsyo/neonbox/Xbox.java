package com.retsyo.neonbox;

import android.content.Intent;
import android.view.Surface;
import com.rfandango.haku_x.NativeCoreActivity;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** The first Xbox, by hakuX. The engine runs on SDL, so its activity owns the picture and asks here for its start-up arguments. */
public final class Xbox extends Engine {
    private final PadState[] pads = {new PadState(), new PadState(), new PadState(), new PadState()}; private final CountDownLatch args = new CountDownLatch(1); private volatile String[] argv = new String[0]; private volatile boolean up, stopping, paused, building; private File auto; private int plugged = 1;

    @Override boolean can(String w) { return w.equals(STATES) || w.equals(KEEP) || w.equals(TRIGGERS); }

    @Override void start(LinkedHashMap<String, String> kv) throws Exception {
        File hdd = new File(act.getFilesDir(), "xbox/hdd"); hdd.mkdirs(); auto = new File(kv.get("auto")); android.os.ParcelFileDescriptor fd = android.os.ParcelFileDescriptor.open(new File(kv.get("rom")), android.os.ParcelFileDescriptor.MODE_READ_ONLY);
        List<String> a = new ArrayList<String>(); a.add("fd:" + fd.detachFd()); a.add(hdd.getPath()); Intent in = act.getIntent(); String state = in.getStringExtra("loadstate"); if (state == null && get(kv, "resume", "0").equals("1")) state = auto.getPath(); if (state != null) a.add("loadstate=" + state); else if (in.getBooleanExtra("relaunch", false)) a.add("relaunch");
        boolean wide = get(kv, "opt.wide", "0").equals("1"), sharp = get(kv, "opt.upscaler", "1").equals("1"); a.add("scale=" + get(kv, "opt.scale", "1")); a.add("aspect=auto"); a.add("fxaa=" + get(kv, "opt.fxaa", "0")); a.add("upscale=" + (sharp ? "sgsr" : "bilinear")); a.add(String.format(Locale.US, "video=%x", 0x00080000 | (wide ? 0x00010000 : 0))); a.add("avpack=hdtv"); a.add("lang=" + Lang.of(T.lang, Lang.XBOX)); a.add("tz=" + TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000); a.add("asyncpipe=" + get(kv, "opt.async", "1")); a.add("prebuild=1"); a.add("devtime=1"); a.add("pads=1");
        String lib = kv.get("driverLib"); if (lib != null) a.add("vkdriver=" + kv.get("driverDir") + "|" + lib + "|" + hooks(act, "xbox").getPath() + "/"); argv = a.toArray(new String[0]);
        send("options", new JSONArray().put(row("wide", T.s("o_wide"), wide ? "1" : "0", onOff())).put(row("upscaler", T.s("f_up"), sharp ? "1" : "0", onOff())).put(row("fxaa", T.s("o_fxaa"), get(kv, "opt.fxaa", "0"), onOff())).put(row("async", T.s("o_shaders"), get(kv, "opt.async", "1"), "1", T.s("o_sh_smooth"), "0", T.s("o_sh_exact"))).toString());
        args.countDown(); startTicks(); startRumble(); }
    /** Called on the engine's own thread, which waits here until everything is worked out. */
    public String[] arguments() { try { args.await(60, TimeUnit.SECONDS); } catch (InterruptedException e) { } up = true; return argv; }

    @Override void surface(Surface s, int w, int h) {}
    @Override void pause(boolean p) { paused = p; if (up) NativeCoreActivity.nativeSetPaused(p); }
    private void push(int p) { if (!up) return; if ((plugged >> p & 1) == 0) { plugged |= 1 << p; NativeCoreActivity.nativeSetPads(plugged); } PadState s = pads[p]; NativeCoreActivity.nativeSetPad(p, s.xbox(), s.xboxAnalog(), PadState.shortOf(s.lx), PadState.shortOf(-s.ly), PadState.shortOf(s.rx), PadState.shortOf(-s.ry)); }
    @Override void button(int p, int id, boolean d) { if (id > 15) return; pads[p].button(id, d); push(p); }
    @Override void axis(int p, int s, float x, float y) { pads[p].axis(s, x, y); push(p); }
    @Override int rumbleOf(int p) { if (!up || paused) return 0; int v = NativeCoreActivity.nativeGetRumble(p); return (v >>> 24 & 255) << 8 | (v >>> 8 & 255); }
    @Override void option(String k, String v) { send("msg", T.s("next_start")); }
    @Override void command(final String c, final String a) { later(new Runnable() { @Override public void run() { if (!up) return; if (c.equals("save")) send("save", save(new File(a)) ? "1" : "0"); else if (c.equals("load")) { if (!new File(a).exists() || NativeCoreActivity.nativeStateCheck(a) != null) { send("load", "0"); return; } ((NativeCoreActivity) act).again("loadstate", a); } } }); }
    private static boolean save(File to) { if (!NativeCoreActivity.nativeStatesAvailable()) return false; File t = new File(to.getPath() + ".new"); String e = NativeCoreActivity.nativeSaveState(t.getPath()); if (e != null) { android.util.Log.w("NeonBox", "xbox state: " + e); t.delete(); return false; } return t.renameTo(to); }
    @Override void tick() { if (!up || stopping) return; String bad = NativeCoreActivity.nativeGetFatal(); if (bad != null) { int k = NativeCoreActivity.nativeGetFatalKind(); android.util.Log.e("NeonBox", "xbox: " + bad); stopTicks(); send("error", k == 1 ? "gpu_driver" : k == 4 ? "device_lost" : k == 3 ? "state" : "rejected"); return; }
        if (NativeCoreActivity.nativeGetRelaunch()) { stopTicks(); ((NativeCoreActivity) act).again("relaunch", null); return; } if (NativeCoreActivity.nativeGetQuit()) { stopTicks(); send("closed", ""); return; }
        int[] b = NativeCoreActivity.nativeGetShaderBuild(); if (b != null && b.length > 1 && b[1] > 0) { building = true; send("progress", T.s("o_shaders") + "|" + b[0] * 100 / b[1]); } else if (building) { building = false; send("progress", ""); }
        float[] f = NativeCoreActivity.nativeGetFrameStats(); if (!paused && f != null && f.length > 0) stats(f[0], 0, 0); }
    @Override void stop() { stopping = true; stopTicks(); stopRumble(); later(new Runnable() { @Override public void run() { if (up && auto != null && NativeCoreActivity.nativeGetFrameShown()) save(auto); send("closed", ""); } }); }
}
