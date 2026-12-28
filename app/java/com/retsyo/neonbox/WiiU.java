package com.retsyo.neonbox;

import android.view.Surface;
import dev.dfd.fractal.nativeinterface.*;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Nintendo Wii U, by Fractal (Cemu). Player 1 holds the GamePad, the others hold Pro Controllers. */
final class WiiU extends Engine {
    //                                  B  Y  -  +  Up  Dn  Lf  Rt  A  X  L  R  ZL ZR L3 R3
    private static final int[] GAMEPAD = {2, 4, 10, 9, 11, 12, 13, 14, 1, 3, 5, 6, 7, 8, 15, 16}, PRO = {2, 4, 10, 9, 12, 13, 14, 15, 1, 3, 5, 6, 7, 8, 16, 17};
    private final CountDownLatch window = new CountDownLatch(1); private volatile boolean running, paused, lost; private boolean given, touching, padView; private final boolean[] joined = new boolean[4]; private int sw, sh, aspect;

    @Override boolean can(String w) { return w.equals(ASPECT); }

    @Override void start(LinkedHashMap<String, String> kv) throws Exception {
        File user = new File(store.root, "wiiu"), data = new File(act.getFilesDir(), "wiiu-data"), inner = new File(act.getFilesDir(), "wiiu-inner"); user.mkdirs(); inner.mkdirs(); assets(act, "wiiu/gameProfiles", new File(data, "gameProfiles")); assets(act, "wiiu/resources", new File(data, "resources"));
        File keys = new File(store.bios, "wiiu/keys.txt"); if (keys.length() > 0) Util.copy(keys, new File(user, "keys.txt"));
        System.loadLibrary("CemuAndroid"); File hooks = hooks(act, "wiiu"), std = new File(hooks, "libc++_shared.so"), mine = new File(act.getApplicationInfo().nativeLibraryDir, "libc++_shared.so"); if (std.length() != mine.length()) { InputStream i = new FileInputStream(mine); OutputStream o = new FileOutputStream(std); try { Util.copy(i, o); } finally { o.close(); i.close(); } }
        NativeEmulation.setDPI(act.getResources().getDisplayMetrics().density); NativeActiveSettings.initializeActiveSettings(user.getPath(), user.getPath(), data.getPath(), user.getPath()); NativeActiveSettings.setNativeLibDir(hooks.getPath()); NativeActiveSettings.setInternalDir(inner.getPath()); NativeEmulation.initializeEmulation();
        NativeSwkbd.out = new NativeSwkbd.Out() { @Override public void ask(String t, int max) { send("keyboard", max + "|" + t); } }; NativeSwkbd.initializeSwkbd();
        boolean sound = !get(kv, "audio", "1").equals("0"); NativeSettings.setAudioDeviceEnabled(sound, true); NativeSettings.setAudioDeviceVolume(100, true); NativeSettings.setPlayBootSound(false); NativeSettings.setAsyncShaderCompile(get(kv, "opt.async", "1").equals("1")); NativeSettings.setVsyncMode(get(kv, "opt.vsync", "1").equals("1") ? 1 : 0); NativeSettings.setUpscalingFilter(Integer.parseInt(get(kv, "opt.upscaler", "5"))); aspect = Integer.parseInt(get(kv, "aspect", "0")); NativeSettings.setFullscreenScaling(aspect == 1 ? 1 : 0); NativeSettings.setConsoleLanguage(Integer.parseInt(Lang.of(T.lang, Lang.WIIU)));
        String lib = kv.get("driverLib"), dd = kv.get("driverDir"); NativeSettings.setCustomDriverPath(lib != null && NativeEmulation.supportsLoadingCustomDriver() ? dd.substring(0, dd.length() - 1) : ""); NativeSettings.saveSettings();
        NativeInput.setControllerType(0, 0); joined[0] = true; for (int i = 1; i < 4; i++) NativeInput.setControllerType(i, -1); NativeInput.setDeviceControllerIndex(0); NativeInput.setDeviceRumble(1f); NativeInput.setDeviceCallbacks(new NativeInput.DeviceCallbacks() { @Override public void vibrate(long ms, int a) { send("rumble", "0," + (Math.min(255, Math.max(0, a)) << 8) + ",0"); } @Override public void cancelVibration() { send("rumble", "0,0,0"); } });
        send("options", new JSONArray().put(row("padview", T.s("o_padview"), "0", onOff())).put(row("upscaler", T.s("o_upscaler"), get(kv, "opt.upscaler", "5"), "0", T.s("f_smooth"), "3", T.s("f_sharp"), "4", "AMD FSR", "5", T.s("f_up"))).put(row("async", T.s("o_shaders"), get(kv, "opt.async", "1"), "1", T.s("o_sh_smooth"), "0", T.s("o_sh_exact"))).put(row("vsync", T.s("o_vsync"), get(kv, "opt.vsync", "1"), onOff())).toString());
        send("window", ""); window.await();
        int r = NativeEmulation.prepareTitle(kv.get("rom")); if (r != 0) throw new IOException(r == 2 || r == 3 ? "wiiu_keys" : r == 1 ? "wiiu_base" : "rejected");
        NativeEmulation.initializeSystems(); NativeEmulation.initializeRenderer(); NativeEmulation.initializeSurface(true); NativeEmulation.launchTitle(); running = true; startTicks(); }

    @Override synchronized void surface(Surface s, int w, int h) { try { if (s == null) { if (given && running && !paused) NativeEmulation.pauseTitle(); given = false; lost = true; return; } sw = w; sh = h; NativeEmulation.setSurfaceSize(w, h, true); if (!given) { NativeEmulation.setSurface(s, true); given = true; if (lost && running && !paused) NativeEmulation.resumeTitle(); lost = false; } window.countDown(); } catch (NativeException e) { send("error", "start"); } }
    @Override synchronized void pause(boolean p) { if (paused == p) return; paused = p; if (!running || !given) return; if (p) NativeEmulation.pauseTitle(); else NativeEmulation.resumeTitle(); }
    private void join(int p) { if (joined[p]) return; joined[p] = true; NativeInput.setControllerType(p, 1); }
    @Override void button(int p, int id, boolean d) { if (!running || id > 15) return; join(p); NativeInput.onOverlayButton(p, (p == 0 ? GAMEPAD : PRO)[id], d); }
    @Override void axis(int p, int s, float x, float y) { if (!running || s > 1) return; join(p); int b = (p == 0 ? 17 : 18) + s * 4; NativeInput.onOverlayAxis(p, b, Math.max(0, -y)); NativeInput.onOverlayAxis(p, b + 1, Math.max(0, y)); NativeInput.onOverlayAxis(p, b + 2, Math.max(0, -x)); NativeInput.onOverlayAxis(p, b + 3, Math.max(0, x)); }
    /** Touching the picture touches the GamePad screen, whichever screen is shown. */
    @Override void pointer(float x, float y, boolean d) { if (!running) return; int px = Math.round(x), py = Math.round(y); if (d && !touching) NativeInput.onTouchDown(px, py, true); else if (d) NativeInput.onTouchMove(px, py, true); else NativeInput.onTouchUp(px, py, true); touching = d; }
    @Override void view(int f, int a, float t) { aspect = a; NativeSettings.setFullscreenScaling(a == 1 ? 1 : 0); }
    @Override void option(String k, String v) { if (k.equals("padview")) { padView = v.equals("1"); NativeEmulation.setReplaceTVWithPadView(padView); } else if (k.equals("upscaler")) NativeSettings.setUpscalingFilter(Integer.parseInt(v)); else if (k.equals("async")) NativeSettings.setAsyncShaderCompile(v.equals("1")); else send("msg", T.s("next_start")); }
    @Override void text(String s) { NativeSwkbd.onTextChanged(s); NativeSwkbd.onFinishedInputEdit(); }
    @Override void tick() { if (running && !paused) stats(NativeEmulation.getFps(), 0, 0); }
    /** The engine has no way to close one game and stay open; the game process ends right after this. */
    @Override void stop() { stopTicks(); pause(true); send("closed", ""); }
}
