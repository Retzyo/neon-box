package com.retsyo.neonbox;

import android.view.Surface;
import kr.co.iefriends.pcsx2.NativeApp;
import org.json.*;
import java.io.*;
import java.util.*;

/** PlayStation 2, by ARMSX2. */
final class Ps2 extends Engine {
    private static final int[] KEY = {96, 99, 109, 108, 19, 20, 21, 22, 97, 100, 102, 103, 104, 105, 106, 107};       // Pads id -> Android key code the engine expects
    private final PadState[] pads = {new PadState(), new PadState()}; private boolean second, mute; private volatile boolean up, closed, paused, stopping; private volatile File resume; private int tries;

    @Override boolean can(String w) { return w.equals(STATES) || w.equals(AUTOSAVE) || w.equals(KEEP) || w.equals(FAST) || w.equals(ASPECT) || w.equals(TRIGGERS); }

    @Override void start(LinkedHashMap<String, String> kv) throws Exception {
        File root = new File(store.root, "ps2"), bios = new File(store.bios, "ps2"); if (new File(bios, "ps2-bios.bin").length() < 1 << 20) throw new IOException("needs_files");
        root.mkdirs(); assets(act, "ps2/resources", new File(root, "resources")); String hooks = hooks(act, "ps2").getPath();
        NativeApp.load(act, Device.info(store).optBoolean("v82")); NativeApp.out = new NativeApp.Out() { @Override public void rumble(int pad, int l, int s) { send("rumble", pad + "," + (l << 8) + "," + (s << 8)); } };
        NativeApp.initialize(root.getPath(), bios.getPath(), act.getFilesDir().getPath(), android.os.Build.VERSION.SDK_INT); if (NativeApp.missingCpuFeature() != null) throw new IOException("cpu");
        set("Filenames", "BIOS", "string", "ps2-bios.bin"); set("InputSources", "SDL", "bool", "false"); set("Achievements", "Enabled", "bool", "false"); set("EmuCore", "EnableFastBoot", "bool", "true"); set("SPU2/Output", "BufferMS", "int", get(kv, "latency", "50").equals("56") ? "50" : "80"); set("SPU2/Output", "SyncMode", "string", "TimeStretch");
        for (int i = 1; i <= 2; i++) { set("Pad" + i, "Type", "string", "DualShock2"); set("Pad" + i, "Deadzone", "float", "0"); set("Pad" + i, "AxisScale", "float", "1.33"); set("Pad" + i, "ButtonDeadzone", "float", "0"); }
        if (!NativeApp.isMemoryCard("mcd001.ps2")) { new File(root, "memcards").mkdirs(); NativeApp.createMemoryCard("mcd001.ps2", 1, 1); } set("MemoryCards", "Slot1_Enable", "bool", "true"); set("MemoryCards", "Slot1_Filename", "string", "mcd001.ps2");
        boolean wide = get(kv, "opt.wide", "0").equals("1"); set("EmuCore", "EnableWideScreenPatches", "bool", "" + wide); for (String[] s : PsTune.ps2(kv)) set(s[0], s[1], s[2], s[3]); set("EmuCore/GS", "accurate_blending_unit", "int", get(kv, "opt.blend", "1")); set("EmuCore/GS", "MaxAnisotropy", "int", "0"); NativeApp.commitSettings();
        String lib = kv.get("driverLib"); if (lib != null) { File tmp = new File(act.getCacheDir(), "ps2-driver"); tmp.mkdirs(); NativeApp.setCustomVulkanDriver(kv.get("driverDir"), lib, tmp.getPath() + "/", hooks); } else NativeApp.setCustomVulkanDriver("", "", "", "");
        String r = get(kv, "opt.renderer", get(kv, "vulkan", "1").equals("1") ? "vk" : "gl"); if (r.equals("sw")) NativeApp.renderSoftware(); else if (r.equals("gl")) NativeApp.renderOpenGL(); else NativeApp.renderVulkan();
        NativeApp.renderUpscalemultiplier(num(get(kv, "opt.upscale", "1"))); NativeApp.setFrameSkip((int) num(get(kv, "opt.skip", "0"))); aspect(wide ? 3 : Integer.parseInt(get(kv, "aspect", "0"))); NativeApp.setPortraitRenderTop(true); NativeApp.setAudioMuted(get(kv, "audio", "1").equals("0")); NativeApp.setPadVibration(true); NativeApp.setDisplayRefreshRate(act.getDisplay() == null ? 60 : act.getDisplay().getRefreshRate());
        send("options", new JSONArray().put(row("renderer", T.s("o_renderer"), r, "vk", "Vulkan", "gl", "OpenGL", "sw", T.s("o_software"))).put(row("wide", T.s("o_wide"), wide ? "1" : "0", onOff())).put(row("blend", T.s("o_blend"), get(kv, "opt.blend", "1"), "0", T.s("o_min"), "1", T.s("o_basic"), "2", T.s("o_medium"), "3", T.s("o_high"), "4", T.s("o_full"))).put(row("eerate", T.s("o_cpu"), get(kv, "opt.eerate", "0"), "auto", T.s("o_auto"), "-2", "60%", "-1", "75%", "0", "100%", "1", "130%", "2", "180%")).put(row("eeskip", T.s("o_cpuskip"), get(kv, "opt.eeskip", "0"), "0", T.s("off"), "1", "1", "2", "2")).put(row("skip", T.s("o_frameskip"), get(kv, "opt.skip", "0"), "0", T.s("off"), "1", "1", "2", "2")).toString());
        if (get(kv, "resume", "0").equals("1")) resume = new File(kv.get("auto"));
        auto = new File(kv.get("auto")); final String rom = kv.get("rom"); up = true; send("window", "");
        Thread t = new Thread(null, new Runnable() { @Override public void run() { NativeApp.runVMThread(rom); closed = true; stopTicks(); int why = NativeApp.getLastBootResult(); if (stopping || why == 0) send("closed", ""); else send("error", why == 3 || why == 4 ? "needs_files" : "rejected"); } }, "ps2", 8L << 20); t.setPriority(Thread.MAX_PRIORITY); t.start(); startTicks(); }
    private File auto;
    private static void set(String s, String k, String t, String v) { NativeApp.setSetting(s, k, t, v); }
    private static float num(String s) { try { return Float.parseFloat(s); } catch (NumberFormatException e) { return 1; } }
    private static void aspect(int a) { NativeApp.setAspectRatio(a == 3 ? 3 : a == 1 ? 0 : 1); }        // engine order: stretch, automatic, 4:3, 16:9

    @Override void surface(Surface s, int w, int h) { if (s == null) NativeApp.onNativeSurfaceDestroyed(); else NativeApp.onNativeSurfaceChanged(s, w, h); }
    @Override void pause(final boolean p) { paused = p; later(new Runnable() { @Override public void run() { if (!up || closed) return; if (p) NativeApp.pause(); else NativeApp.resume(); } }); }
    @Override void button(int port, int id, boolean d) { if (!up || port > 1 || id > 15) return; use(port); pads[port].button(id, d); int v = d ? 32767 : 0; if (id == Pads.L2) v = Math.round(pads[port].l2() * 32767); if (id == Pads.R2) v = Math.round(pads[port].r2() * 32767); NativeApp.setPadButtonForPort(port, KEY[id], v, v > 0); }
    @Override void axis(int port, int s, float x, float y) { if (!up || port > 1) return; use(port); pads[port].axis(s, x, y); if (s == 2) { key(port, 104, pads[port].l2()); key(port, 105, pads[port].r2()); return; } int b = s == 0 ? 110 : 120; key(port, b, -y); key(port, b + 2, y); key(port, b + 1, x); key(port, b + 3, -x); }        // up, right, down, left
    private static void key(int port, int code, float v) { int r = Math.round(Math.max(0, Math.min(1, v)) * 32767); NativeApp.setPadButtonForPort(port, code, r, r > 0); }
    private void use(int port) { if (port == 1 && !second) { second = true; NativeApp.enablePad2(); } }
    @Override void fast(int m) { NativeApp.speedhackLimitermode(m > 1 ? 1 : 0, 3, m > 1); }
    @Override void view(int f, int a, float t) { aspect(a); }
    @Override void option(String k, String v) { int n = (int) num(v); if (k.equals("upscale")) NativeApp.renderUpscalemultiplier(num(v)); else if (k.equals("skip")) NativeApp.setFrameSkip(n); else if (k.equals("eerate")) { set("EmuCore/Speedhacks", "EECycleRate", "int", "" + PsTune.rate(v)); set("EmuCore/Speedhacks", "DynamicEECycleRate", "bool", "" + v.equals("auto")); NativeApp.commitSettings(); } else if (k.equals("eeskip")) NativeApp.speedhackEecycleskip(n); else send("msg", T.s("next_start")); }
    @Override void command(final String c, final String a) { later(new Runnable() { @Override public void run() { if (closed) return; if (c.equals("save")) send("save", save(new File(a)) ? "1" : "0"); else if (c.equals("autosave")) { if (resume == null) save(new File(a)); } else if (c.equals("load")) send("load", load(new File(a)) > 0 ? "1" : "0"); } }); }
    private static boolean save(File to) { File t = new File(to.getPath() + ".new"); return NativeApp.saveStateToPath(t.getPath()) && t.renameTo(to); }
    /** The engine only loads a file whose name carries the running game's own serial, so it gets a copy with that name: a state that brings the game down is still in its slot afterwards. Without room for a copy the state itself lends its name. */
    private static int load(File f) { if (!f.exists()) return -1; String want = NativeApp.getGamePathSlot(1); if (want == null) return 0; File t = new File(f.getParentFile(), new File(want).getName()); boolean lent = false; try { Util.copy(f, t); } catch (IOException e) { if (!(lent = f.renameTo(t))) return -1; } try { return NativeApp.loadStateFromFile(t.getPath()); } finally { if (lent) t.renameTo(f); else t.delete(); } }
    @Override void tick() { if (closed || paused) return; if (resume != null && NativeApp.getVPS() > 1) { final File f = resume; int r = load(f); if (r > 0) { resume = null; send("resumed", ""); } else if (r < 0 || ++tries > 40) { resume = null; send("load", "0"); } } stats(NativeApp.getVPS(), Math.max(1, NativeApp.getNominalFrameRate()), Math.max(NativeApp.getGpuUsage(), Math.max(NativeApp.getCpuThreadUsage(), NativeApp.getGsThreadUsage()))); }
    @Override void stop() { stopping = true; later(new Runnable() { @Override public void run() { if (!closed && auto != null && resume == null) save(auto); NativeApp.shutdown(); } }); }
}
