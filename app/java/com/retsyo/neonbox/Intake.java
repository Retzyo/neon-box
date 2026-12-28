package com.retsyo.neonbox;

import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import org.json.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** System files and drivers the person picked: what each one is, whether there is room for it, and where it goes. One after the other, and every file gets an answer. Kept apart from the menu's screen, because Android may close that one and open another in the middle. */
final class Intake {
    private static final LinkedList<Uri> PICKED = new LinkedList<Uri>(); private static int ok; private static JSONArray bad = new JSONArray();
    /** How many games have one save here and another one in a backup that waits for an answer; 0 when none waits. */
    static volatile int clash; static volatile boolean busy;

    static void add(MainActivity a, List<Uri> us) { synchronized (PICKED) { PICKED.addAll(us); if (clash > 0 || !a.take("files")) return; } work(a, null); }
    /** The answer about the saves: "mine", "backup", or anything else to leave the whole backup out. */
    static void answer(MainActivity a, String which) { synchronized (PICKED) { if (clash == 0 || !a.take("files")) return; } work(a, which); }
    private static void work(final MainActivity a, final String which) { new Thread("files") { @Override public void run() { busy = true;
        if (which != null) settle(a.store(), which);
        while (true) { Uri u; int wait; JSONObject told = null; synchronized (PICKED) { wait = clash; u = wait > 0 ? null : PICKED.poll(); if (u == null) { busy = false; a.give("files"); if (wait == 0) { told = report(); ok = 0; bad = new JSONArray(); } } } if (u != null) { one(a, u); continue; } if (wait > 0) a.send("clash", wait); else a.send("imported", told); a.send("resume", a.state()); if (wait == 0) SwitchShelf.read(a); return; } } }.start(); }
    private static JSONObject report() { try { return new JSONObject().put("ok", ok).put("bad", bad); } catch (JSONException e) { return new JSONObject(); } }

    private static synchronized void one(final MainActivity a, Uri u) {
        Store s = a.store(); String n = "?"; File t = null, mine = new File(s.root, "incoming");
        try { long size = size(a, u); n = name(a, u); String no = Bios.wrong(n, head(a, u)); if (no != null) throw new IOException(no); t = direct(u, size); if (t == null) t = copy(a, u, new File(mine, n.replaceAll("[^\\w.-]", "_")), size, new Bar(a, "files")); bring(a, s, n, t, mine, true);
        } catch (Throwable e) { android.util.Log.w("NeonBox", "file", e); String m = String.valueOf(e.getMessage()); m = m.equals(Bios.DAMAGED) ? T.s("file_bad", n) : m.equals("unknown") ? T.s("bios_unknown", n) : m.matches("bios_(?:game|packed|piece)|keys_(?:bad|part)") ? T.s(m, n) : n + ": " + (m.equals("game_open") ? T.s(m) : T.why(e, "write_fail")); for (int i = 0; i < bad.length(); i++) if (bad.optString(i).equals(m)) return; bad.put(m); }        // two hundred loose pieces of firmware are one answer
        finally { Util.deleteTree(mine); } }
    private static void bring(MainActivity a, Store s, String n, File t, File mine, boolean open) throws IOException {
        String want = t.length() == 0 ? Bios.DAMAGED : Bios.known(t); if (Bios.DAMAGED.equals(want)) throw new IOException(want); boolean sw = s.system("switch").has("cores"); if (want == null && n.matches("(?i).*\\.keys(?:\\.txt)?") || Bios.KEYS.equals(want) && n.matches("(?i)dev.*")) { if (sw) throw new IOException("keys_bad"); want = null; }
        if (want != null && want.startsWith("switch-")) { if (!sw) throw new IOException("unknown"); if (a.playing("switch")) throw new IOException("game_open"); File root = new File(s.root, "switch"); a.at("files", 0);
            if (want.equals(Bios.ZIPS)) { if (!open) throw new IOException("unknown"); IOException no = null; int got = ok; for (String x : Bios.inner(t)) { File z = new File(mine, "inner/one.zip"); try { bring(a, s, n, Bios.inner(t, x, z), mine, false); } catch (IOException e) { if (no == null || !"unknown".equals(e.getMessage())) no = e; } finally { z.delete(); } if (clash > 0) return; } if (no != null && (ok == got || !"unknown".equals(no.getMessage()))) throw no; return; }
            if (want.equals(Bios.BACKUP)) { Bios.unpack(t, want, root, new Bar(a, "files")); int c = Backup.clashes(root).size(); if (c > 0) { clash = c; return; } Backup.merge(root, true); keep(s, root); ok++; return; }
            Bios.Keys k = Bios.keys(t); if (want.equals(Bios.FIRMWARE)) { Bios.unpack(t, want, root, new Bar(a, "files")); keep(s, root); ok++; } if (k.any()) { keys(s, k); ok++; } return; }
        JSONObject b = s.bios(want == null ? n : want); if (b == null) throw new IOException("unknown"); File d = s.biosFile(b); d.getParentFile().mkdirs(); if (!t.getParentFile().equals(mine)) Util.room(d, t.length()); if (!t.getParentFile().equals(mine) || !t.renameTo(d)) Util.copy(t, d); ok++; }
    /** Keys the person brings. Ones that cannot start any game, together with what is here, are told now and not when a game fails. */
    private static void keys(Store s, Bios.Keys k) throws IOException { File d = new File(s.bios, "switch/prod.keys"); d.getParentFile().mkdirs(); boolean part = false; if (!k.prod.isEmpty()) { Bios.Keys all = d.length() > 0 ? Bios.Keys.of(Util.bytes(d)) : new Bios.Keys(); all.add(k); part = !all.need().isEmpty(); if (!part) Bios.Keys.join(d, k.prod); } Bios.Keys.join(new File(s.bios, "switch/title.keys"), k.title); if (part) throw new IOException("keys_part"); }
    private static synchronized void settle(Store s, String which) { File root = new File(s.root, "switch"); try { if (which.matches("mine|backup")) { Backup.merge(root, which.equals("mine")); keep(s, root); ok++; } } catch (Throwable e) { android.util.Log.w("NeonBox", "backup", e); bad.put(T.why(e, "write_fail")); } finally { Backup.drop(root); clash = 0; } }
    /** The console's page reads what is there from the system files folder. Nothing a key file here has is lost to a poorer one. */
    private static void keep(Store s, File root) throws IOException { for (String n : new String[] {"prod.keys", "title.keys"}) { File k = new File(root, "keys/" + n), d = new File(s.bios, "switch/" + n); d.getParentFile().mkdirs(); if (!k.isFile()) continue; Bios.Keys x = Bios.Keys.of(Util.bytes(k)); Map<String, String> m = n.equals("prod.keys") ? x.prod : x.title; if (!m.isEmpty()) Bios.Keys.join(d, m); else if (d.length() == 0 && Backup.keys(k) > 0) Util.copy(k, d); } String[] reg = new File(root, Bios.REGISTERED).list(); if (reg != null && reg.length > 20) Util.write(new File(s.bios, "switch/firmware"), "" + reg.length); }

    // ---- the saves' way out ----
    /** All saves of all Switch games into one zip in Download/Neon Box, which this app takes back like any other backup. */
    static void export(final MainActivity a) { if (!a.take("export")) return; new Thread("export") { @Override public void run() { try { a.send("toast", out(a)); } catch (Throwable e) { android.util.Log.w("NeonBox", "export", e); a.send("toast", T.why(e, "write_fail")); } finally { a.give("export"); } a.send("resume", a.state()); } }.start(); }
    private static synchronized String out(MainActivity a) throws IOException { if (a.playing("switch")) return T.s("game_open"); Store s = a.store(); File f = new File(shared(), "Switch saves " + new SimpleDateFormat("yyyy-MM-dd HH-mm-ss", Locale.ROOT).format(new Date()) + ".zip"); a.at("export", 0); return Backup.export(new File(s.root, "switch"), f, new Bar(a, "export")) > 0 ? T.s("saves_out", "Download/Neon Box/" + f.getName()) : T.s("saves_none"); }
    private static File shared() { return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Neon Box"); }

    static void driver(final MainActivity a, final Uri u) { if (!a.take("driver")) return; new Thread("driver") { @Override public void run() { File t = new File(a.getCacheDir(), "driver.zip"); try { copy(a, u, t, size(a, u), null); a.store().set("driver", Drivers.install(a.store(), t, Build.VERSION.SDK_INT)); a.send("toast", T.s("driver_ok")); } catch (Throwable e) { android.util.Log.w("NeonBox", "driver", e); a.send("toast", T.why(e, "driver_bad")); } finally { t.delete(); a.give("driver"); } a.send("resume", a.state()); } }.start(); }

    // ---- the picked file ----
    private static String name(MainActivity a, Uri u) { if ("file".equals(u.getScheme())) return new File(u.getPath()).getName(); String n = null; Cursor c = a.getContentResolver().query(u, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null); try { if (c != null && c.moveToFirst()) n = c.getString(0); } finally { if (c != null) c.close(); } return n == null || n.isEmpty() ? "file" : n; }
    /** -1 when the other app does not say. */
    private static long size(MainActivity a, Uri u) { if ("file".equals(u.getScheme())) return new File(u.getPath()).length(); Cursor c = a.getContentResolver().query(u, new String[] {OpenableColumns.SIZE}, null, null, null); try { return c != null && c.moveToFirst() && !c.isNull(0) ? c.getLong(0) : -1; } finally { if (c != null) c.close(); } }
    /** The file where it is, when this app may read it there: a backup can have gigabytes, and a copy would need the room twice. */
    private static File direct(Uri u, long size) { try { File f = "file".equals(u.getScheme()) ? new File(u.getPath()) : MainActivity.path(u.getAuthority(), DocumentsContract.getDocumentId(u)); return f != null && size > 0 && f.isFile() && f.canRead() && f.length() == size ? f : null; } catch (RuntimeException e) { return null; } }
    /** The first bytes are enough to see that somebody picked a game. */
    private static byte[] head(MainActivity a, Uri u) throws IOException { byte[] h = new byte[0x200]; InputStream i = a.getContentResolver().openInputStream(u); if (i == null) throw new IOException("read"); try { int n, at = 0; while (at < h.length && (n = i.read(h, at, h.length - at)) > 0) at += n; } finally { i.close(); } return h; }
    private static File copy(MainActivity a, Uri u, File t, long size, Util.Progress p) throws IOException { Util.room(t.getParentFile(), Math.max(0, size)); t.getParentFile().mkdirs(); InputStream i = a.getContentResolver().openInputStream(u); if (i == null) throw new IOException("read"); long done = 0; try { OutputStream o = new FileOutputStream(t); try { byte[] b = new byte[1 << 16]; int n; while ((n = i.read(b)) > 0) { o.write(b, 0, n); done += n; if (p != null && size > 4 << 20) p.at(done, size); } } finally { o.close(); } } finally { i.close(); } if (done < size) throw new IOException(Bios.DAMAGED); return t; }
    /** Tells the page how far something is, once for every hundredth of it. */
    static final class Bar implements Util.Progress { private final MainActivity a; private final String tag; private int last = -2; Bar(MainActivity m, String t) { a = m; tag = t; } @Override public void at(long d, long t) { int p = t > 0 ? (int) Math.min(100, d * 100 / t) : -1; if (p == last) return; last = p; a.at(tag, p); } }

    // ---- what an earlier run left half-done ----
    /** Once, when the app starts. Nothing newer than this start is touched, and what a running game may be writing gets an hour. */
    static synchronized void tidy(MainActivity a, long born) {
        Store s = a.store(); File root = new File(s.root, "switch"); for (File f : new File[] {new File(s.root, "incoming"), new File(root, Bios.IN), new File(root, Bios.REGISTERED + ".new"), new File(s.drivers, ".new")}) gone(f, born); if (root.isDirectory()) Backup.heal(root); parts(s.bios, born);
        for (File f : files(a.getCacheDir())) if (f.getName().matches("in-.*|driver\\.zip|.*\\.part")) gone(f, born); else if (f.getName().matches(".*\\.apk|own-driver\\.zip")) gone(f, born - 3600000);
        for (File f : files(a.getFilesDir())) if (f.getName().endsWith(".tmp")) gone(f, born - 3600000); for (File f : files(shared())) if (f.getName().matches("Switch saves .*\\.part")) gone(f, born); }
    private static File[] files(File d) { File[] l = d.listFiles(); return l == null ? new File[0] : l; }
    private static void parts(File d, long born) { for (File f : files(d)) if (f.isDirectory()) parts(f, born); else if (f.getName().endsWith(".part")) gone(f, born); }
    private static void gone(File f, long before) { if (f.exists() && f.lastModified() < before) Util.deleteTree(f); }
    private Intake() {}
}
