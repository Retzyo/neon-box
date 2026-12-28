package com.retsyo.neonbox;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.os.Process;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** What is known about the Switch games in the library: their real names, covers, updates and add-ons. The engine reads them in a process of its own (SwitchShelfService), because a damaged file can bring it down. That process writes one line for every file into NOTES; this side only reads them, and writes there only when the other one is gone. */
final class SwitchShelf {
    static final String NOTES = "switchnotes.txt", TODO = "switchtodo", ADD = "switchaddons", FIRMWARE = "firmware", ENGINE = "engine"; private static final String SHELF = "switchshelf"; static final char READING = '!', AGAIN = '?', LOST = 'x';
    private static final AtomicBoolean ON = new AtomicBoolean(); private static volatile int left; static volatile int patience = 20, rest = 180;       // seconds for the reader to appear, and to wait after it went down

    // ---- for the menu ----
    /** Asked with every look at the menu, so it only reads two small files. */
    static JSONObject state(Store s) { try { return new JSONObject().put("fw", s.load(SHELF).optString("fw")).put("add", addons(s).size()).put("left", left); } catch (JSONException e) { return new JSONObject(); } }
    /** The updates and add-ons the last scan found, wherever they lie. */
    static List<String> addons(Store s) { return Store.list(s.load(ADD).optJSONArray("list")); }
    /** Puts what is known into the entries of the library. The engine's answer wins over a file's name: what it knows as an update leaves the games, and a game that looked like an update comes back. Call it while holding the store, between reading and saving the library. */
    static void dress(Store s, JSONArray games) throws JSONException {
        Map<String, JSONObject> notes = notes(s); List<String> add = new ArrayList<String>(), was = addons(s); Set<String> covers = new HashSet<String>(Arrays.asList(names(covers(s)))); String own = covers(s).getPath() + "/";
        for (int i = games.length() - 1; i >= 0; i--) { JSONObject g = games.getJSONObject(i), n = notes.get(g.optString("p")); if (g.optString("s").equals("switch") && n != null && n.optString("k").matches("[ud]")) { add.add(g.optString("p")); games.remove(i); } }
        for (String p : was) { JSONObject n = notes.get(p); if (n != null && n.optString("k").equals("g")) games.put(new JSONObject().put("p", p).put("n", SwitchFiles.title(name(p))).put("s", "switch").put("z", SwitchFiles.size(new File(p)))); else if (!add.contains(p)) add.add(p); }
        if (!add.equals(was)) s.save(ADD, new JSONObject().put("list", new JSONArray(add)));
        Map<Long, int[]> more = new HashMap<Long, int[]>(); for (String p : add) { long id = id(p, notes); int[] c = more.get(SwitchFiles.base(id)); if (c == null) more.put(SwitchFiles.base(id), c = new int[2]); JSONObject n = notes.get(p); c[id != 0 && SwitchFiles.kind(id) == SwitchFiles.UPDATE || n != null && n.optString("k").equals("u") ? 0 : 1]++; } more.remove(0L);
        for (int i = 0; i < games.length(); i++) { JSONObject g = games.getJSONObject(i); if (g.optString("s").equals("switch")) one(g, notes, covers, own, more.get(id(g.optString("p"), notes))); } }
    private static void one(JSONObject g, Map<String, JSONObject> notes, Set<String> covers, String own, int[] more) throws JSONException { String p = g.optString("p"), a = g.optString("a"), c = Util.key(p) + ".jpg"; JSONObject n = notes.get(p); long id = id(p, notes); if (id != 0) g.put("id", SwitchFiles.hex(id)); if (a.startsWith(own)) { g.remove("a"); a = ""; } if (n != null && n.optString("k").equals("g")) { if (!n.optString("n").isEmpty()) g.put("n", n.optString("n")); if (!n.optString("v").isEmpty()) g.put("v", n.optString("v")); if (a.isEmpty() && n.has("a") && covers.contains(c)) g.put("a", own + c); } if (more != null) g.put("up", more[0]).put("dl", more[1]); else { g.remove("up"); g.remove("dl"); } }
    /** Brings what was learned into the saved library and into the games played last. */
    static void refresh(Store s) { try (Util.Hold h = s.hold()) { JSONObject lib = s.load("library"), last = s.load("recent"); JSONArray g = lib.optJSONArray("games"), r = last.optJSONArray("list"); if (g != null) { String was = g.toString(); dress(s, g); if (!was.equals(g.toString())) s.save("library", lib); }
            Map<String, JSONObject> notes = notes(s); String own = covers(s).getPath() + "/"; Set<String> covers = new HashSet<String>(Arrays.asList(names(covers(s)))); if (r != null) { String was = r.toString(); for (int i = 0; i < r.length(); i++) if (r.getJSONObject(i).optString("s").equals("switch")) one(r.getJSONObject(i), notes, covers, own, null); if (!was.equals(r.toString())) s.save("recent", last); }
            JSONObject f = notes.get(FIRMWARE); String fw = f != null && f.optString("m").equals(firmware(s)) ? f.optString("n") : ""; JSONObject now = new JSONObject().put("fw", fw).put("m", firmware(s)); if (!now.toString().equals(s.load(SHELF).toString())) s.save(SHELF, now); } catch (JSONException e) { android.util.Log.w("NeonBox", "shelf", e); } }

    // ---- the notes ----
    static File covers(Store s) { return new File(s.ctx.getFilesDir(), "covers"); }
    static File file(Store s) { return new File(s.ctx.getFilesDir(), NOTES); }
    private static String[] names(File d) { String[] l = d.list(); return l == null ? new String[0] : l; }
    /** The last word about every file. Half a line, from a process that ended while it wrote, is no word. */
    static Map<String, JSONObject> notes(Store s) { Map<String, JSONObject> m = new LinkedHashMap<String, JSONObject>(); String t = Util.read(file(s)); if (t != null) for (String l : t.split("\n")) if (!l.isEmpty()) try { JSONObject o = new JSONObject(l); m.put(o.getString("p"), o); } catch (JSONException e) { } return m; }
    /** One writer at a time: the reader while it lives, else the menu. */
    static synchronized void note(Store s, JSONObject o) { try { RandomAccessFile f = new RandomAccessFile(file(s), "rw"); try { long n = f.length(); boolean torn = false; if (n > 0) { f.seek(n - 1); torn = f.read() != '\n'; } f.seek(n); f.write(((torn ? "\n" : "") + o + "\n").getBytes("UTF-8")); } finally { f.close(); } } catch (IOException e) { android.util.Log.w("NeonBox", "note", e); } }
    /** A game cut in pieces is called like its folder. */
    static String name(String path) { File f = new File(path); return f.getName().equals("00") ? f.getParentFile().getName() : f.getName(); }
    private static long id(String p, Map<String, JSONObject> notes) { JSONObject n = notes.get(p); if (n != null && !n.optString("id").isEmpty()) try { return Long.parseLong(n.optString("id"), 16); } catch (NumberFormatException e) { } return SwitchFiles.id(name(p)); }
    static String mark(File f) { return SwitchFiles.size(f) + "|" + f.lastModified(); }
    private static String keys(Store s) { return mark(new File(s.bios, "switch/prod.keys")) + "|" + mark(new File(s.bios, "switch/title.keys")); }
    private static String firmware(Store s) { File d = new File(s.root, "switch/" + Bios.REGISTERED); return names(d).length + "|" + d.lastModified(); }
    private static File engine(Store s) { return SwitchEngine.file(new File(s.ctx.getApplicationInfo().nativeLibraryDir)); }

    /** What the engine has not read yet, or read before the file, the keys or its updates changed. */
    static JSONObject todo(Store s) throws JSONException {
        Map<String, JSONObject> notes = notes(s); JSONArray l = new JSONArray(), games = s.load("library").optJSONArray("games"); String keys = keys(s), with = keys + "|" + engine(s).length(); JSONObject o = new JSONObject().put("keys", keys).put("with", with).put("list", l), e = notes.get(ENGINE); if (e != null && e.optString("k").charAt(0) == READING && e.optString("m").equals(with)) return o;        // it went down before it had even seen a game
        if (names(new File(s.root, "switch/" + Bios.REGISTERED)).length > 0) put(l, notes.get(FIRMWARE), new JSONObject().put("p", FIRMWARE).put("m", firmware(s)).put("t", "f"), keys, null);
        List<String> add = addons(s); Map<Long, JSONArray> up = new HashMap<Long, JSONArray>(); for (String p : add) { long id = id(p, notes); if (id != 0 && SwitchFiles.kind(id) == SwitchFiles.UPDATE) { JSONArray a = up.get(SwitchFiles.base(id)); if (a == null) up.put(SwitchFiles.base(id), a = new JSONArray()); a.put(p); } } Set<String> covers = new HashSet<String>(Arrays.asList(names(covers(s))));
        for (int i = 0; games != null && i < games.length(); i++) { JSONObject g = games.getJSONObject(i); if (!g.optString("s").equals("switch")) continue; String p = g.optString("p"); File f = new File(p); if (!f.isFile()) continue; JSONArray u = up.get(id(p, notes)); JSONObject x = new JSONObject().put("p", p).put("m", mark(f)).put("t", "g"); if (u != null) x.put("u", u).put("c", Util.key(u.toString())); put(l, notes.get(p), x, keys, covers); }
        for (String p : add) if (SwitchFiles.id(name(p)) == 0 && new File(p).isFile()) put(l, notes.get(p), new JSONObject().put("p", p).put("m", mark(new File(p))).put("t", "d"), keys, null); return o; }
    private static void put(JSONArray l, JSONObject n, JSONObject x, String keys, Set<String> covers) { if (!known(n, x, keys) || covers != null && n.has("a") && !covers.contains(Util.key(n.optString("p")) + ".jpg")) l.put(x); }
    /** A file that brought the reader down stays alone until it changes; one it could not open is tried again with other keys. */
    private static boolean known(JSONObject n, JSONObject x, String keys) { if (n == null || !n.optString("m").equals(x.optString("m"))) return false; char k = n.optString("k").charAt(0); return k == READING || k != AGAIN && (k != LOST && !x.optString("t").equals("f") || !n.has("w") || n.optString("w").equals(keys)) && (k != SwitchFiles.GAME || n.optString("c").equals(x.optString("c"))); }

    // ---- reading ----
    private static boolean ready(Store s) { File k = new File(s.bios, "switch/prod.keys"); try { return k.length() > 0 && engine(s).exists() && !Intake.busy && Environment.isExternalStorageManager() && !Crash.gameAlive(s.ctx) && Bios.Keys.of(Util.bytes(k)).need().isEmpty(); } catch (IOException e) { return false; } }
    private static boolean alive(Store s) { List<ActivityManager.RunningAppProcessInfo> l = ((ActivityManager) s.ctx.getSystemService(Context.ACTIVITY_SERVICE)).getRunningAppProcesses(); if (l != null) for (ActivityManager.RunningAppProcessInfo p : l) if (p.processName.endsWith(":reader")) return true; return false; }
    /** Starts the reader when there is something for it. Comes back at once; the page hears "resume" whenever there is something new to show. */
    static void read(final MainActivity a) { if (!ON.compareAndSet(false, true)) return; new Thread("shelf") { @Override public void run() { try { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND); rounds(a); } catch (JSONException | InterruptedException | RuntimeException e) { android.util.Log.w("NeonBox", "shelf", e); } finally { boolean n = left > 0; left = 0; ON.set(false); if (n) a.send("resume", a.state()); } } }.start(); }
    private static void rounds(MainActivity a) throws JSONException, InterruptedException {
        Store s = a.store(); if (!alive(s)) { blame(s); tidy(s); } if (file(s).lastModified() >= new File(s.ctx.getFilesDir(), "library.json").lastModified() || !s.load(SHELF).optString("m").equals(firmware(s))) refresh(s);
        for (int before = Integer.MAX_VALUE; ready(s);) {
            JSONObject t = todo(s); JSONArray l = t.getJSONArray("list"); if (l.length() == 0 || l.length() >= before) return; before = l.length(); left(l, s); s.save(TODO, t); try { if (!alive(s)) s.ctx.startService(new Intent(s.ctx, SwitchShelfService.class)); } catch (IllegalStateException | SecurityException e) { return; }        // Android starts nothing for an app that is not on the screen; the next look at the menu tries again
            a.send("resume", a.state()); for (int i = 0; i < patience * 10 && !alive(s); i++) Thread.sleep(100); int slow = 3 + l.length() / 100, n = 0; long seen = file(s).length(); while (alive(s)) { Thread.sleep(1000); if (++n % slow == 0 && file(s).length() != seen) { seen = file(s).length(); refresh(s); left(l, s); a.send("resume", a.state()); } }
            boolean fell = blame(s); refresh(s); left(l, s); a.send("resume", a.state()); if (fell) for (int i = 0; i < rest && !Crash.gameAlive(s.ctx); i++) Thread.sleep(1000); } }        // Android calls an app that falls twice in a short time broken
    private static void left(JSONArray l, Store s) { Map<String, JSONObject> notes = notes(s); int n = 0; for (int i = 0; i < l.length(); i++) { JSONObject x = l.optJSONObject(i), o = notes.get(x.optString("p")); if (x.optString("t").equals("g") && (o == null || !o.optString("m").equals(x.optString("m")) || o.optString("k").charAt(0) == AGAIN || o.optString("k").charAt(0) == READING && !o.has("b"))) n++; } left = n; }
    /** The reader is gone in the middle of a file. When Android or the person ended it, the file gets another try, three at most; else it is to blame. Gives back whether one was. */
    static boolean blame(Store s) { boolean fell = false; for (JSONObject n : notes(s).values()) if (n.optString("k").equals("" + READING) && !n.has("b")) try { if (n.optInt("t") < 3 && innocent(s)) note(s, n.put("k", "" + AGAIN)); else { note(s, n.put("b", 1)); fell = true; } } catch (JSONException e) { } return fell; }
    private static boolean innocent(Store s) { try { for (ApplicationExitInfo i : ((ActivityManager) s.ctx.getSystemService(Context.ACTIVITY_SERVICE)).getHistoricalProcessExitReasons(null, 0, 16)) if (i.getProcessName().endsWith(":reader")) { int r = i.getReason(); return r == ApplicationExitInfo.REASON_LOW_MEMORY || r == ApplicationExitInfo.REASON_USER_REQUESTED || r == ApplicationExitInfo.REASON_USER_STOPPED || r == ApplicationExitInfo.REASON_PERMISSION_CHANGE || r == ApplicationExitInfo.REASON_SIGNALED && i.getStatus() == 9; } } catch (RuntimeException e) { } return false; }
    /** Notes and covers of games that are gone go too. A card that is only out of the phone is not gone. */
    static void tidy(Store s) { if (!Environment.isExternalStorageManager()) return; Map<String, JSONObject> notes = notes(s); int all = notes.size(); Set<String> keep = new HashSet<String>(); StringBuilder t = new StringBuilder(); for (Iterator<Map.Entry<String, JSONObject>> i = notes.entrySet().iterator(); i.hasNext();) { Map.Entry<String, JSONObject> e = i.next(); String p = e.getKey(); if (p.startsWith("/") && !new File(p).exists() && there(p)) { i.remove(); continue; } if (e.getValue().has("a")) keep.add(Util.key(p) + ".jpg"); t.append(e.getValue()).append('\n'); }
        if (notes.size() < all || file(s).length() > 4096 + 2L * t.length()) Util.write(file(s), t.toString()); for (String c : names(covers(s))) if (!keep.contains(c)) new File(covers(s), c).delete(); }
    private static boolean there(String p) { String[] x = p.split("/"); if (!p.startsWith("/storage/") || x.length < 4) return true; String[] l = new File(x[2].equals("emulated") ? "/storage/emulated/" + x[3] : "/storage/" + x[2]).list(); return l != null && l.length > 0; }

    // ---- keys and firmware that lie about ----
    private static volatile JSONObject near; private static final String FILES = "nsp|xci|xc\\d|ns\\d|nro|nca|iso|bin|cue|chd|cso|rvz|wbfs|png|jpe?g|webp|mp[34]|pdf|apk|txt|srm|nes|sfc|smc|gba|gbc?|nds|n64|z64|7z|rar|pbp|rpx|wu[ax]";
    /** Looks for keys and firmware where people keep them: Download, the games' folders and the ones around these. {keys, title, fw}: a path each, "" when there is nothing that is missing here or better than what is here. It ends after most of a second, whatever is left. */
    static JSONObject nearby(Store s) {
        String[] r = {"", "", ""}; if (Environment.isExternalStorageManager()) try { long end = SystemClock.uptimeMillis() + 800; File sd = Environment.getExternalStorageDirectory(); LinkedHashMap<File, Integer> at = new LinkedHashMap<File, Integer>(); at.put(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), 2); List<String> mine = Store.list(s.settings().optJSONArray("folders")); for (String f : mine) if (!at.containsKey(new File(f))) at.put(new File(f), 2); for (String f : mine) { File p = new File(f).getParentFile(); if (p != null && p.canRead() && !at.containsKey(p)) at.put(p, 1); } if (!at.containsKey(sd)) at.put(sd, 0);
            Bios.Keys here = keysOf(new File(s.bios, "switch/prod.keys")), t = keysOf(new File(s.bios, "switch/title.keys")); int top = here.need().isEmpty() ? here.top() : -1; boolean fw = names(new File(s.root, "switch/" + Bios.REGISTERED)).length > 20; String best = ""; int zips = 0, files = 0; LinkedList<Object[]> q = new LinkedList<Object[]>(); for (Map.Entry<File, Integer> e : at.entrySet()) q.add(new Object[] {e.getKey(), e.getValue()}); Set<String> seen = new HashSet<String>();
            while (!q.isEmpty() && files < 6000 && SystemClock.uptimeMillis() < end) { Object[] x = q.poll(); File d = (File) x[0]; int deep = (Integer) x[1]; if (!seen.add(d.getPath() + (deep > 0 ? "+" : ""))) continue; String[] l = names(d); Arrays.sort(l); for (String n : l) { files++; String e = Util.ext(n); if (n.startsWith(".") || n.equals("Android") || files > 6000 || SystemClock.uptimeMillis() > end) continue; File f = new File(d, n); boolean key = !n.toLowerCase(Locale.ROOT).startsWith("dev") && (e.equals("keys") || n.matches("(?i).*\\.keys\\.txt|(?:prod|title).*\\.txt")), zip = e.equals("zip") && n.matches("(?i).*(?:firm|fw|key|switch|nsw|prod|\\d+\\.\\d+\\.\\d+).*") && zips < 8;
                    if (!key && !zip) { if (deep > 0 && !e.matches(FILES) && !e.equals("zip") && f.isDirectory()) q.add(new Object[] {f, deep - 1}); continue; } if (key && (f.length() > 4 << 20 || !f.isFile())) continue; if (zip) zips++; Bios.Keys k; try { if (zip) { String w = Bios.known(f); if (w == null || w.equals(Bios.DAMAGED) || w.equals(Bios.BACKUP)) continue; if (w.equals(Bios.FIRMWARE) && !fw && (best.isEmpty() || Bios.newer(n, best))) { best = n; r[2] = f.getPath(); } } k = Bios.keys(f); } catch (IOException | RuntimeException z) { continue; }
                    if (k.need().isEmpty() && k.top() > top) { top = k.top(); r[0] = f.getPath(); } if (r[1].isEmpty() && !t.title.keySet().containsAll(k.title.keySet())) r[1] = f.getPath(); } } } catch (RuntimeException e) { android.util.Log.w("NeonBox", "nearby", e); }
        try { return near = new JSONObject().put("keys", r[0]).put("title", r[1]).put("fw", r[2]); } catch (JSONException e) { return new JSONObject(); } }
    private static Bios.Keys keysOf(File f) { try { return Bios.Keys.of(Util.bytes(f)); } catch (IOException e) { return new Bios.Keys(); } }
    /** Brings in what nearby found, after the person's tap. The files stay where they are. */
    static void take(MainActivity a) { JSONObject n = near != null ? near : nearby(a.store()); Set<Uri> u = new LinkedHashSet<Uri>(); for (String k : new String[] {"keys", "title", "fw"}) if (!n.optString(k).isEmpty()) u.add(Uri.fromFile(new File(n.optString(k)))); near = null; if (!u.isEmpty()) Intake.add(a, new ArrayList<Uri>(u)); }
    private SwitchShelf() {}
}
