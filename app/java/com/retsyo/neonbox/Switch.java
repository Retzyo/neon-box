package com.retsyo.neonbox;

import android.os.PowerManager;
import android.system.*;
import android.view.Surface;
import org.json.*;
import org.yuzu.yuzu_emu.NativeLibrary;
import org.yuzu.yuzu_emu.applets.keyboard.SoftwareKeyboard;
import org.yuzu.yuzu_emu.disk_shader_cache.DiskShaderCacheProgress;
import org.yuzu.yuzu_emu.features.input.NativeInput;
import org.yuzu.yuzu_emu.utils.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.CountDownLatch;

/** Nintendo Switch, by the Eden engine from an APK the person already has. Every player holds a Pro Controller. */
final class Switch extends Engine {
    //                                  B  Y  -   +   Up  Dn  Lf  Rt  A  X  L  R  ZL ZR L3 R3
    private static final int[] KEY = {1, 3, 11, 10, 13, 15, 12, 14, 0, 2, 6, 7, 8, 9, 4, 5}; private static final int PRO = 3;
    private final CountDownLatch window = new CountDownLatch(1); private final boolean[] joined = {true, false, false, false, false, false, false, false};
    /** Not this object itself: later() locks that, and is called from the engine's threads. */
    private final Object gate = new Object();
    /** playing: the game itself runs, its shaders are loaded. held: we stopped the engine, because of the menu or because there is no screen. */
    private volatile boolean up, playing, paused, held, lost, ended, stopping; private volatile int failure = -1, next = -1; private volatile long since; private boolean blind, touching, oldKeys, two; private Surface screen;
    private SwitchGame game; private SwitchPadMotion motion; private int[][] shake; private boolean pin, turbo, boosted, quick, hung; private int beats, shown; private File log; private long logRead; private String asked, rom; private int broke = -1;
    /** What a problem report says about this game. It is kept in a small file, because the game may end without a word. */
    private final JSONObject told = new JSONObject(); private final JSONObject used = new JSONObject(); private final Report.Watch watch = new Report.Watch();

    @Override boolean can(String w) { return w.equals(FAST) || w.equals(ASPECT) || w.equals(REPORT); }

    @Override void start(LinkedHashMap<String, String> kv) throws Exception {
        this.rom = kv.get("rom"); final String rom = SwitchFiles.open(new File(act.getFilesDir(), "split"), kv.get("rom")); final boolean brew = homebrew(rom); if (brew && cut(new File(rom))) throw new IOException("switch_bad");
        File root = new File(store.root, "switch"), keys = new File(store.bios, "switch/prod.keys"), titles = new File(store.bios, "switch/title.keys"), mine = new File(root, "keys"); Backup.heal(root); mine.mkdirs(); if (keys.length() > 0) Util.copy(keys, new File(mine, "prod.keys")); if (titles.length() > 0) Util.copy(titles, new File(mine, "title.keys")); if (!brew && new File(mine, "prod.keys").length() == 0) throw new IOException("needs_files");
        String engine = SwitchEngine.load(SwitchEngine.pick(kv.get("opt.engine"), brew ? 0 : SwitchFiles.game(new File(kv.get("rom"))))); final boolean fresh = engine.equals(SwitchEngine.NEW); two = engine.equals(SwitchEngine.TWO); tell("engine", engine);
        // started and stopped arrive while the engine holds its own lock: calling back into it from there would freeze it for good.
        NativeLibrary.out = new NativeLibrary.Out() { @Override public void started() { if (playing) later(new Runnable() { @Override public void run() { again(); } }); } @Override public void stopped(int r) {} @Override public void failed(int r) { failure = r; } @Override public void program(int i) { next = i; } };
        DiskShaderCacheProgress.out = new DiskShaderCacheProgress.Out() { @Override public void progress(int stage, int done, int total) { loading(stage, done, total); } };
        SoftwareKeyboard.out = new SoftwareKeyboard.Out() { @Override public void ask(String t, int max) { send("keyboard", max + "|" + t); } };
        final File flags = new File(root, "turnip_flags"), kept = new File(root, "driver_shaders"); final String build = Drivers.build(kv.get("driverDir"), kv.get("driverLib")); Util.write(flags, ""); try { for (Map.Entry<String, String> e : Drivers.told(root, flags, build).entrySet()) Os.setenv(e.getKey(), e.getValue(), true); } catch (ErrnoException e) { android.util.Log.w("NeonBox", "shader cache", e); }
        new Thread("old-shaders") { @Override public void run() { for (File f : Drivers.stale(store, kept, build)) Util.deleteTree(f); } }.start(); asked = kv.get("driverDir");
        final boolean careful = get(kv, "opt.compat", "0").equals("1"); log = new File(root, "log/eden_log.txt"); pin = !careful && get(kv, "opt.pin", "1").equals("1"); turbo = !careful && get(kv, "turbo", "0").equals("1"); tell("rom", new File(kv.get("rom")).getName()); tell("driver", kv.containsKey("driverLib") ? new File(get(kv, "driverDir", "")).getName() : ""); stage("opening");
        NativeLibrary.setAppDirectory(root.getCanonicalPath()); NativeConfig.initializeGlobalConfig(); if (careful) NativeConfig.setString("log_filter", "*:Info Service.FS:Debug"); NativeLibrary.initializeSystem(false); NativeLibrary.reloadProfiles();
        NativeFreedrenoConfig.setFreedrenoBasePath(act.getCacheDir().getPath()); NativeFreedrenoConfig.initializeFreedrenoConfig(); NativeFreedrenoConfig.reloadFreedrenoConfig(); NativeLibrary.playTimeManagerInit();
        File redirect = new File(root, "gpu/vk_file_redirect"); redirect.mkdirs(); NativeLibrary.initializeGpuDriver(hooks(act, "switch").getPath() + "/", get(kv, "driverDir", new File(act.getFilesDir(), "gpu_driver").getPath() + "/"), kv.get("driverLib"), redirect.getPath() + "/"); NativeInput.reloadInputDevices();
        NativeLibrary.reloadKeys(); if (!brew && !NativeLibrary.areKeysPresent()) throw new IOException("switch_keys");
        firmware(); if (fresh && !brew) oldKeys = oldKeys(keys); tell("old_keys", oldKeys); String id = GameMetadata.getIsValid(rom) ? GameMetadata.getProgramId(rom) : ""; if (!id.isEmpty() && !NativeLibrary.isFirmwareAvailable() && NativeLibrary.gameRequiresFirmware(id)) throw new IOException("switch_fw");
        JSONArray added = new JSONArray(); if (!brew) for (String f : extras(store, rom, SwitchRecipe.hex(id))) { NativeLibrary.addFileToFilesystemProvider(f); added.put(new File(f).getName()); } tell("id", SwitchRecipe.hex(id)); tell("extras", added);
        Drivers.moved(root, SwitchRecipe.hex(id), build);
        game = new SwitchGame(store, SwitchRecipe.hex(id), !careful && !get(kv, "quality", "auto").equals("fixed"), get(kv, "opt.docked", "0") + " " + get(kv, "opt.res", "3") + " " + kv.containsKey("driverLib") + " " + engine); int level = (int) Float.parseFloat(get(kv, "opt.res", "3")), res = SwitchRecipe.size(game.auto ? SwitchRecipe.start(game.id, level) : level, game.step); String calm = get(kv, "opt.stable", ""); if (calm.isEmpty() ? game.steady : calm.equals("1")) Util.write(flags, "sysmem"); set("resolution_setup", res); set("use_disk_shader_cache", true); set(SwitchRecipe.settings(game.id, res, fresh || two));
        if (kv.containsKey("opt.accuracy")) { int a = Integer.parseInt(kv.get("opt.accuracy")); if (a >= 0) set("gpu_accuracy", a); } if (!get(kv, "opt.async", "").isEmpty()) set("use_asynchronous_shaders", kv.get("opt.async").equals("1")); if (calm.isEmpty() ? game.precise : calm.equals("1")) set("use_asynchronous_gpu_emulation", false); if (careful) set(SwitchRecipe.compatible());
        // Homebrew may read the clock's speed itself, and Eden's direct way of running code (1) aborts on that instruction; its translator (0) knows it.
        set("cpu_backend", brew ? 0 : 1); set("use_docked_mode", get(kv, "opt.docked", "0").equals("1") ? 1 : 0); set("aspect_ratio", get(kv, "aspect", "0").equals("1") ? 4 : 0); set("audio_muted", get(kv, "audio", "1").equals("0")); set("language_index", Integer.parseInt(Lang.of(T.lang, Lang.SWITCH))); NativeLibrary.applySettings(); tell("settings", used); tell("careful", careful); tell("pin", pin); tell("motion", get(kv, "opt.motion", "1")); tell("sysmem", calm.isEmpty() ? game.steady : calm.equals("1")); tell("size", game.auto ? "auto, step " + game.step : "fixed");
        for (int i = 0; i < 8; i++) NativeInput.setStyleIndexImpl(i, PRO); NativeInput.connectControllersImpl(joined);
        shake = SwitchPadRumble.attach(this); if (get(kv, "opt.motion", "1").equals("1")) motion = new SwitchPadMotion(act);
        send("options", SwitchMenu.rows(kv).toString());
        up = true; send("window", ""); window.await(); send("progress", T.s("preparing") + "|-1"); play(rom, 0, true); startTicks(); }

    /** Engines differ: newer ones dropped use_reactive_flushing, and with it the middle one of three levels of accuracy, so that 1 is their highest. */
    private static boolean knows(String k) { return !NativeConfig.getDefaultToString(k).isEmpty(); }
    private void set(String k, Object v) { if ((k.equals("use_reactive_flushing") || k.equals("rescale_hack")) && !knows(k)) return; if (k.equals("gpu_accuracy") && v.equals(2) && (two || !knows("use_reactive_flushing"))) v = 1; try { used.put(k, v); } catch (JSONException e) { } if (v instanceof Boolean) NativeConfig.setBoolean(k, (Boolean) v); else NativeConfig.setInt(k, (Integer) v); }
    private void set(Map<String, Object> m) { for (Map.Entry<String, Object> e : m.entrySet()) set(e.getKey(), e.getValue()); }
    private void tell(String k, Object v) { synchronized (told) { try { told.put(k, v); } catch (JSONException e) { } } }
    private void stage(String s) { tell("stage", s); keepNote(); }
    /** The engine keeps its last lines to itself until some more come, so a game that stops saying anything would hide just the lines that tell why. */
    private void keepNote() { try { Native.flushLogs(); } catch (LinkageError e) { } synchronized (told) { store.save("switchrun", told); } }

    /** One run of the engine. A game that hands over to another program inside the same file gets a second run, on a new thread. */
    private void play(final String path, final int index, final boolean first) {
        Thread t = new Thread(null, new Runnable() { @Override public void run() {
            NativeLibrary.run(path, index, first); boolean black; synchronized (gate) { playing = held = false; black = blind; blind = lost; } if (motion != null) motion.run(false); SwitchPadRumble.quiet(Switch.this, shake); int n = next; next = -1; if (n >= 0 && failure < 0 && !stopping) { play(path, n, false); return; }
            ended = true; stopTicks(); boost(false); game.save(); tell("result", failure); stage("ended"); if (failure >= 0 && !stopping && !(failure == 5 && black)) { String w = why(failure); send("error", w.equals("switch_addon") && !pack(path) ? "switch_bad" : w); } else send("closed", ""); } }, "switch", 8L << 20); t.setPriority(Thread.MAX_PRIORITY); t.start(); }

    /** The engine's own numbers (core.h, and from 7 on loader.h) as a word for the person. */
    static String why(int r) {
        if (r == 5) return "gpu_driver"; if (r == 3 || r == 4) return "switch_fw"; if (r == 2) return "switch_bad"; if (r < 7) return "start";
        switch (r - 7) { case 12: return "switch_load"; case 13: case 14: case 15: case 18: case 19: case 20: case 21: case 22: case 23: return "switch_old"; case 24: case 25: case 52: case 60: return "switch_addon"; case 26: return "switch_update"; default: return "switch_bad"; } }

    /** The engine takes a file full of noise for an add-on: a real one begins as a package does. */
    private static boolean pack(String path) { try { RandomAccessFile f = new RandomAccessFile(path, "r"); try { return f.readInt() == 0x50465330; } finally { f.close(); } } catch (IOException e) { return false; } }

    /** Homebrew carries this mark and needs no keys. */
    static boolean homebrew(String path) { if (!Util.ext(path).equals("nro")) return false; try { RandomAccessFile f = new RandomAccessFile(path, "r"); try { f.seek(16); return f.readInt() == 0x4E524F30; } finally { f.close(); } } catch (IOException e) { return false; } }
    /** Homebrew says at 24 how long it is, and the engine reads that much without looking: with half a file it would crash. */
    static boolean cut(File f) { try { RandomAccessFile r = new RandomAccessFile(f, "r"); try { if (r.length() < 128) return true; r.seek(24); return (Integer.reverseBytes(r.readInt()) & 0xFFFFFFFFL) > r.length(); } finally { r.close(); } } catch (IOException e) { return true; } }
    /** Updates and add-ons for this game: the files next to it and everything the last scan found. The engine picks the newest and what belongs to the game. */
    static List<String> extras(Store s, String rom, String id) {
        Set<String> games = new HashSet<String>(), all = new LinkedHashSet<String>(); JSONArray lib = s.load("library").optJSONArray("games"); if (lib != null) for (int i = 0; i < lib.length(); i++) { JSONObject g = lib.optJSONObject(i); if (g != null) games.add(g.optString("p")); }
        List<String> found = new ArrayList<String>(); File[] near = new File(rom).getParentFile().listFiles(); if (near != null) for (File f : near) if (!games.contains(f.getPath())) found.add(f.getPath()); found.addAll(SwitchShelf.addons(s));
        for (String p : found) if (all.size() < 400 && !p.equals(rom) && Util.ext(p).matches("nsp|xci") && fits(new File(p).getName(), id) && new File(p).isFile()) all.add(p); return new ArrayList<String>(all); }
    private static final java.util.regex.Pattern ID = java.util.regex.Pattern.compile("(?<![0-9A-Fa-f])(01[0-9A-Fa-f]{14})(?![0-9A-Fa-f])");
    /** A name with another game's number in it is left out; an update and its add-ons share all but the last four digits, and one bit of those. */
    static boolean fits(String name, String id) { java.util.regex.Matcher m = ID.matcher(name); if (!id.matches("01[0-9A-Fa-f]{14}") || !m.find()) return true; long k = ~0x1FFFL; do { if ((Long.parseLong(m.group(1), 16) & k) == (Long.parseLong(id, 16) & k)) return true; } while (m.find()); return false; }
    private void note(String k, Object v) { if (!v.equals(store.load("switchinfo").opt(k))) try { store.save("switchinfo", store.load("switchinfo").put(k, v)); } catch (JSONException e) { } }
    /** Firmware newer than the keys: a game may then load for ever without a word. The engine opens every system file to find out, so it is asked once for each pair. */
    private boolean oldKeys(File keys) { JSONObject o = store.load("switchinfo"); String pair = o.optString("fw") + " " + keys.length() + " " + keys.lastModified(); if (o.optString("fw").isEmpty()) return false; if (!pair.equals(o.optString("pair"))) { note("old_keys", NativeLibrary.firmwareNeedsNewerKeys()); note("pair", pair); } return store.load("switchinfo").optBoolean("old_keys"); }
    private void firmware() { String v = NativeLibrary.firmwareVersion(); if (v == null || !v.matches("\\d+(\\.\\d+)+")) v = ""; note("fw", v); }

    /** On the engine's thread, between loading and playing, with no lock held: the one place where a game can be made to wait, or be given up, safely. */
    private void loading(int stage, int done, int total) {
        if (stage != 2) { tell("stage", "preparing " + stage + ", " + done + " of " + total + " shaders"); synchronized (gate) { if (stage == 0 && blind && screen != null && !lost) NativeLibrary.surfaceChanged(screen); if (stopping) park(); } send("progress", total > 0 && done < total ? T.s("o_shaders") + "|" + done * 100L / total : T.s("preparing") + "|-1"); return; }
        synchronized (gate) { while (stopping || paused || lost) if (stopping) park(); else nap(); since = System.nanoTime(); playing = true; held = blind = false; if (motion != null) motion.run(true); } stage("running"); send("progress", watch.seen ? "" : T.s("preparing") + "|-1"); }
    private void nap() { try { gate.wait(); } catch (InterruptedException e) { } }
    /** The process is about to go: nothing may be half written when it does. */
    private void park() { while (true) nap(); }
    /** Stops or continues the engine, whatever it did before. When this returns, nothing is drawn any more. */
    private void hold() { synchronized (gate) {
        boolean h = paused || lost; gate.notifyAll(); if (!playing || stopping || ended || h == held) return; held = h; if (motion != null) motion.run(!h);
        // A game that waits for text can never be stopped by the engine, which would wait for it for good: the question is taken back first.
        SoftwareKeyboard.away(h); if (h) { NativeLibrary.pauseEmulation(); SwitchPadRumble.quiet(this, shake); } else NativeLibrary.unpauseEmulation(); } }
    /** The engine sets itself going once more right after loading, over a pause that came in between. */
    private void again() { synchronized (gate) { if (held && playing && !stopping && !ended) NativeLibrary.pauseEmulation(); } }

    // The old window is kept until the new one is here (no surfaceDestroyed): the engine still points at it, and a frame drawn to freed memory is a crash.
    @Override void surface(Surface s, int w, int h) { synchronized (gate) { if (!up || ended) return; if (s == null) { lost = blind = true; hold(); return; } if (stopping) return; screen = s; NativeLibrary.surfaceChanged(s); lost = false; hold(); window.countDown(); } }
    @Override void pause(final boolean p) { paused = p; later(new Runnable() { @Override public void run() { if (paused != p) return; hold(); if (p && playing && !ended) { boost(false); game.save(); } } }); }
    private void join(int p) { if (joined[p]) return; joined[p] = true; NativeInput.connectControllersImpl(joined); }
    @Override void button(int p, int id, boolean d) { if (!playing || ended || id > 15) return; join(p); NativeInput.onOverlayButtonEventImpl(p, KEY[id], d ? 1 : 0); }
    @Override void axis(int p, int s, float x, float y) { if (!playing || ended || s > 1) return; join(p); NativeInput.onOverlayJoystickEventImpl(p, s, x, -y); }
    @Override void pointer(float x, float y, boolean d) { if (!playing || ended) return; if (!d) NativeInput.onTouchReleased(0); else if (touching) NativeInput.onTouchMoved(0, x, y); else NativeInput.onTouchPressed(0, x, y); touching = d; }
    /** It doubles the console's own clock for pictures, so it waits until the first one was seen: a game opens the way the engine expects. */
    @Override void fast(int m) { quick = m > 1; if (playing && watch.seen) NativeLibrary.setTurboSpeedLimit(quick); }
    /** seen: the screen looked at the game and it was not black. report: everything known so far goes into the files a report is made of. */
    @Override void command(String c, String a) { if (c.equals("seen") && !watch.seen) { watch.seen = true; tell("first_picture_after_s", beats); send("progress", ""); if (quick && playing && !ended) NativeLibrary.setTurboSpeedLimit(true); } else if (c.equals("report")) { tell("fast_forward", quick); keepNote(); } }
    @Override void view(int f, int a, float t) { NativeConfig.setInt("aspect_ratio", a == 1 ? 4 : 0); NativeLibrary.applySettings(); }
    @Override void option(String k, String v) { send("msg", T.s("next_start")); }
    @Override void text(String s) { int had = SoftwareKeyboard.reply(s); if (had < 0 || !playing || ended) return; for (int i = 0; i < had; i++) NativeLibrary.submitInlineKeyboardInput(67); NativeLibrary.submitInlineKeyboardText(s); NativeLibrary.submitInlineKeyboardInput(66); }        // the engine adds to what was there
    /** Once a second. The engine starts its threads while a game boots: look often at first, then now and then. */
    @Override void tick() {
        int n = beats++; if (pin && !ended && (n < 60 || n % 5 == 0)) Native.pinHot(); if (!playing || ended || held) { if (!playing && !ended && n % 5 == 0) keepNote(); return; } double[] s = NativeLibrary.getPerfStats(); if (s != null && s.length > 1) stats(s[1], 0, 0); int building = NativeLibrary.getShadersBuilding(); if (watch.dark(building)) { tell("dark", "nothing seen for a minute"); keepNote(); send("progress", ""); send("dark", oldKeys ? "keys" : ""); } if (!watch.seen) send("look", s != null && s.length > 1 && s[1] > 0 ? "1" : "0"); if (n % 5 != 0) return; speeds(s, building);
        String news = news(); if (SwitchRecipe.lost(news)) { hung = true; stopTicks(); game.gpuLost(); send("error", "device_lost"); return; }
        if (broke < 0 && SwitchRecipe.quit(news)) { broke = beats; tell("quit", SwitchRecipe.code(news)); } if (broke >= 0 && !watch.seen && beats - broke >= 5) { gaveUp(); return; }        // some games stumble like this and play on, so a picture counts for more
        if (asked != null) { String l = head(log); if (l.contains("Report: Driver: ")) { if (Drivers.missed(asked, l)) send("driver_failed", ""); asked = null; } }
        boost(turbo); boolean picture = s != null && s.length > 1 && s[1] >= 1; if (picture && ++shown > 12 && !quick && building == 0) game.sample((float) s[1]); }        // the first minute says little
    private void speeds(double[] s, int building) { tell("running_s", beats); tell("picture_seen", watch.seen); tell("shaders_building", building); if (s != null && s.length > 3) for (int i = 0; i < 4; i++) tell(new String[] {"console_fps", "game_fps", "frame_time", "speed"}[i], Math.round(s[i] * 1000) / 1000.0); keepNote(); }
    /** Only on a cool phone, and given back when it gets warm: a hot GPU would be slowed down anyway. */
    private void boost(boolean on) { if (on) { int heat = ((PowerManager) act.getSystemService(android.content.Context.POWER_SERVICE)).getCurrentThermalStatus(); on = boosted ? heat < 2 : heat == 0; } if (on != boosted) { boosted = on; Native.gpuTurbo(on); } }
    /** The game closed itself. Its file is the first thing to look at, and that takes a while with a big one. */
    private void gaveUp() { hung = true; stopTicks(); stage("closed itself"); send("progress", T.s("checking_file") + "|0"); new Thread("check") { @Override public void run() { SwitchFiles.Check c = SwitchFiles.check(new File(rom), new SwitchFiles.Going() { private int was; @Override public boolean on(int p) { if (p != was) send("progress", T.s("checking_file") + "|" + (was = p)); return !stopping; } }); if (stopping) return; tell("file", c == null ? "could not be checked" : c.toString()); keepNote(); send("error", c == null || c.parts == 0 && !c.cut ? "switch_stop" : c.good() ? "switch_quit" : c.cut ? "switch_bad" : "switch_altered"); } }.start(); }
    /** What the engine added to its log since the last look. */
    private String news() { long size = log.length(); if (size == logRead || size == 0) return ""; try { RandomAccessFile f = new RandomAccessFile(log, "r"); try { long from = Math.max(size < logRead ? 0 : logRead - 32, size - (256 << 10)); byte[] b = new byte[(int) (size - Math.max(0, from))]; f.seek(Math.max(0, from)); f.readFully(b); logRead = size; return new String(b, "ISO-8859-1"); } finally { f.close(); } } catch (IOException e) { return ""; } }
    /** The first part of the log, where the engine names the driver it got. */
    private static String head(File f) { try { InputStream in = new FileInputStream(f); try { byte[] b = new byte[256 << 10]; int n = 0; for (int r; n < b.length && (r = in.read(b, n, b.length - n)) > 0;) n += r; return new String(b, 0, n, "ISO-8859-1"); } finally { in.close(); } } catch (IOException e) { return ""; } }
    /** In its first moments a game cannot be stopped: the engine hangs in its own shutdown. Nothing is lost then, and the process ends after "closed" anyway. */
    @Override void stop() { keepNote(); synchronized (gate) { stopping = true; gate.notifyAll(); if (motion != null) motion.run(false); } stopTicks(); SoftwareKeyboard.away(true); later(new Runnable() { @Override public void run() { if (game != null) game.save(); if (playing && !ended && !hung && System.nanoTime() - since > 2000000000L) NativeLibrary.stopEmulation(); else send("closed", ""); } }); }
}
