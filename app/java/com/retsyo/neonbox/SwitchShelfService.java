package com.retsyo.neonbox;

import android.app.Service;
import android.content.Intent;
import android.os.*;
import android.os.Process;
import org.json.*;
import org.yuzu.yuzu_emu.NativeLibrary;
import org.yuzu.yuzu_emu.utils.GameMetadata;
import java.io.*;
import java.nio.file.Files;
import java.util.*;

/** The reader: a process of its own that opens Switch games with the engine, one after the other, and writes down what they are. It says which file it is about to open first, so that a file that brings it down is known. It never runs beside a game, and it ends when the list does. */
public final class SwitchShelfService extends Service {
    /** What the reader asks the engine; tests have one of their own. */
    interface Eye { void open(File dir) throws IOException; String firmware(); boolean valid(String p); long id(String p); String title(String p); String maker(String p); String version(String p, List<String> updates); byte[] icon(String p); void done(); }
    static volatile int limit = 60; private volatile boolean stop; private Thread thread; private static String now; private static JSONObject word; private static int ticks;

    @Override public IBinder onBind(Intent i) { return null; }
    @Override public int onStartCommand(Intent i, int f, int id) { if (thread == null) { thread = new Thread(null, new Runnable() { @Override public void run() { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND); Store s = new Store(SwitchShelfService.this); watch(s); try { work(s, new Eden()); } catch (Throwable e) { android.util.Log.w("NeonBox", "reader", e); } stopSelf(); Process.killProcess(Process.myPid()); } }, "reader", 8L << 20); thread.start(); } return START_NOT_STICKY; }       // its own end: the engine does not let go of its memory
    @Override public void onDestroy() { stop = true; }

    /** A file that keeps the engine busy for a minute never ends. Seconds are counted here and not by a clock, because Android may put the whole process to sleep. */
    private static void watch(final Store s) { Thread t = new Thread("watch") { @Override public void run() { while (true) { try { Thread.sleep(1000); } catch (InterruptedException e) { return; } synchronized (SwitchShelfService.class) { if (now != null && ++ticks > limit) { try { SwitchShelf.note(s, word.put("b", 1)); } catch (JSONException e) { } Process.killProcess(Process.myPid()); } } } } }; t.setDaemon(true); t.start(); }
    private static synchronized void begin(Store s, JSONObject x, Map<String, JSONObject> notes) throws JSONException { JSONObject n = notes.get(x.optString("p")); word = new JSONObject().put("p", x.optString("p")).put("m", x.optString("m")).put("k", "" + SwitchShelf.READING).put("t", 1 + (n != null && n.optString("m").equals(x.optString("m")) ? n.optInt("t") : 0)); ticks = 0; now = x.optString("p"); SwitchShelf.note(s, word); }
    private static synchronized void end(Store s, JSONObject o) { now = null; SwitchShelf.note(s, o); }

    void work(Store s, Eye e) throws Exception {
        JSONObject job = s.load(SwitchShelf.TODO); JSONArray l = job.optJSONArray("list"); if (l == null || l.length() == 0) return; Map<String, JSONObject> notes = SwitchShelf.notes(s); String keys = job.optString("keys"); File dir = new File(s.ctx.getCacheDir(), "reader"); Util.deleteTree(dir);
        // a folder of its own with links to the real keys and firmware: the engine writes settings and logs into its folder, and those of the games are not to be touched
        link(new File(s.bios, "switch/prod.keys"), new File(dir, "keys/prod.keys")); link(new File(s.bios, "switch/title.keys"), new File(dir, "keys/title.keys")); link(new File(s.root, "switch/" + Bios.REGISTERED), new File(dir, Bios.REGISTERED));
        JSONObject eng = new JSONObject().put("p", SwitchShelf.ENGINE).put("m", job.optString("with")); begin(s, eng, notes); e.open(dir); end(s, eng.put("k", "g"));
        try { for (int i = 0; i < l.length() && !stop && !Crash.gameAlive(s.ctx); i++) { JSONObject x = l.getJSONObject(i), o; begin(s, x, notes); try { o = look(s, e, x, dir, keys); } catch (Exception | LinkageError t) { android.util.Log.w("NeonBox", "reader", t); o = lost(x, keys); } end(s, o); e.done(); } } finally { Util.deleteTree(dir); } }
    private static void link(File from, File to) throws IOException { if (!from.exists()) return; to.getParentFile().mkdirs(); Files.createSymbolicLink(to.toPath(), from.getCanonicalFile().toPath()); }
    private static JSONObject base(JSONObject x, char k) throws JSONException { JSONObject o = new JSONObject().put("p", x.optString("p")).put("m", x.optString("m")).put("k", "" + k); if (x.has("c")) o.put("c", x.optString("c")); return o; }
    private static JSONObject lost(JSONObject x, String keys) throws JSONException { JSONObject o = base(x, SwitchShelf.LOST); return keys == null ? o : o.put("w", keys); }
    private static JSONObject look(Store s, Eye e, JSONObject x, File dir, String keys) throws Exception {
        String p = x.optString("p"); if (p.equals(SwitchShelf.FIRMWARE)) { String v = e.firmware(); return base(x, 'g').put("n", v == null || !v.matches("\\d[\\d.]*") ? "" : v).put("w", keys); }
        SwitchFiles.Look k = SwitchFiles.look(new File(p)); if (!k.known || !k.whole) return lost(x, null);        // the engine believes every number in a file, so a damaged one never gets there
        char t = k.kind(); if (t == SwitchFiles.UPDATE || t == SwitchFiles.ADDON) return base(x, t).put("id", SwitchFiles.hex(t == SwitchFiles.UPDATE ? k.id | 0x800 : k.id | 0x1000));
        // the engine looks at the first piece only when it is asked whether a game in pieces is one, but it reads the title from all of them
        File parts = new File(dir, "split"); String q = SwitchFiles.open(parts, p); boolean cut = new File(q).getName().equals("00"); if (!e.valid(q) && !(cut && !SwitchFiles.plain(e.title(q)).isEmpty())) return p.toLowerCase(Locale.ROOT).endsWith(".nro") ? base(x, 'g') : lost(x, keys); long id = e.id(q); if (id != 0 && SwitchFiles.kind(id) != SwitchFiles.GAME) return base(x, SwitchFiles.kind(id)).put("id", SwitchFiles.hex(id));
        JSONObject o = base(x, 'g'); if (id != 0) o.put("id", SwitchFiles.hex(id)); if (x.optString("t").equals("d")) return o.put("m", "");        // it is a game after all: next time it is read like one
        List<String> up = new ArrayList<String>(); for (String u : Store.list(x.optJSONArray("u"))) if (SwitchFiles.look(new File(u)).whole) up.add(SwitchFiles.open(parts, u)); o.put("n", SwitchFiles.plain(e.title(q))).put("d", SwitchFiles.plain(e.maker(q))).put("v", cut && up.isEmpty() ? "" : SwitchFiles.plain(e.version(q, up)));
        byte[] b = e.icon(q); if (b != null && b.length > 100 && b.length < 4 << 20 && ((b[0] & 255) == 0xFF && (b[1] & 255) == 0xD8 || (b[0] & 255) == 0x89 && b[1] == 'P') && Util.write(new File(SwitchShelf.covers(s), Util.key(p) + ".jpg"), b)) o.put("a", 1); return o; }

    private static final class Eden implements Eye {
        @Override public void open(File dir) throws IOException { SwitchEngine.load("1"); NativeLibrary.setAppDirectory(dir.getCanonicalPath()); NativeLibrary.initializeSystem(false); NativeLibrary.reloadKeys(); }
        @Override public String firmware() { return NativeLibrary.firmwareVersion(); }
        @Override public boolean valid(String p) { return GameMetadata.getIsValid(p); }
        @Override public long id(String p) { try { return Long.parseUnsignedLong(GameMetadata.getProgramId(p)); } catch (NumberFormatException e) { return 0; } }
        @Override public String title(String p) { return GameMetadata.getTitle(p); }
        @Override public String maker(String p) { return GameMetadata.getDeveloper(p); }
        /** The version is that of the newest update the engine has been told of. */
        @Override public String version(String p, List<String> up) { NativeLibrary.clearFilesystemProvider(); NativeLibrary.addFileToFilesystemProvider(p); for (String u : up) NativeLibrary.addFileToFilesystemProvider(u); return GameMetadata.getVersion(p, true); }
        @Override public byte[] icon(String p) { return GameMetadata.getIcon(p); }
        @Override public void done() { GameMetadata.resetMetadata(); NativeLibrary.clearFilesystemProvider(); }
    }
}
