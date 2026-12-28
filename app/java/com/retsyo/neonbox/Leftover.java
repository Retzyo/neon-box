package com.retsyo.neonbox;

import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

/** What earlier versions kept for PC games: gigabytes in the app's own folders, with the person's saves in them. Nothing reads them any more, but only the person may throw them away. */
final class Leftover {
    private static File[] all(Context c, Store s) { File d = c.getDataDir(), f = c.getFilesDir(); return new File[] {new File(d, "rootfs"), new File(d, "one"), new File(d, "storage"), new File(d, "vortek"), new File(d, ".vk-api-version"), new File(d, "shared_prefs/" + c.getPackageName() + "_preferences.xml"), new File(f, "pulseaudio"), new File(f, "tmp"), new File(f, "profiles"), new File(f, "installed_components"), new File(c.getCacheDir(), "soundfont"), new File(s.states, "winlator")}; }

    /** What was measured last, rounded up; 0 when nothing is left. */
    static int megabytes(Store s) { return s.load("leftover").optInt("mb"); }
    /** Once is enough, because nothing writes there any more. A removal that was cut in the middle goes on here: the person has said yes, and half of it is of no use. */
    static synchronized void measure(Context c, Store s) { Util.deleteTree(new File(c.getFilesDir(), "winart")); JSONObject n = s.load("leftover"); if (n.optBoolean("go")) { if (!Crash.gameAlive(c)) wipe(c, s, null); } else if (!n.has("mb")) note(s, walk(c, s, false, null, 0), false); }
    static void drop(final MainActivity a) { if (Crash.gameAlive(a)) { a.send("toast", T.s("game_open")); return; } if (!a.take("old")) return; new Thread("old") { @Override public void run() { try { wipe(a, a.store(), new Intake.Bar(a, "old")); } finally { a.give("old"); } a.send("resume", a.state()); } }.start(); }
    static synchronized void wipe(Context c, Store s, Util.Progress p) { long b = (long) megabytes(s) << 20; note(s, b, true); walk(c, s, true, p, b); note(s, walk(c, s, false, null, 0), false); }
    private static void note(Store s, long bytes, boolean go) { try { if (bytes > 0 || go) s.save("leftover", new JSONObject().put("mb", (bytes + (1 << 20) - 1) >> 20).put("go", go)); else s.delete("leftover"); } catch (JSONException e) { } }

    /** Adds up the files and, with drop, removes them. Java's own walk does not go through links, and here that matters: the drives of Windows are links to the phone's storage, to its cards and back into itself. */
    private static long walk(Context c, Store s, final boolean drop, final Util.Progress p, final long total) {
        final long[] n = {0}; for (File f : all(c, s)) try { Files.walkFileTree(f.toPath(), new SimpleFileVisitor<Path>() {
            @Override public FileVisitResult visitFile(Path x, BasicFileAttributes b) { if (b.isRegularFile()) n[0] += b.size(); if (drop) gone(x); if (p != null) p.at(n[0], total); return FileVisitResult.CONTINUE; }
            @Override public FileVisitResult visitFileFailed(Path x, IOException e) { return FileVisitResult.CONTINUE; }
            @Override public FileVisitResult postVisitDirectory(Path x, IOException e) { if (drop) gone(x); return FileVisitResult.CONTINUE; } }); } catch (IOException e) { } return n[0]; }
    private static void gone(Path x) { try { Files.delete(x); } catch (IOException e) { android.util.Log.w("NeonBox", "left", e); } }

    /** The PC games in the lists of an earlier version, also in lists that Android brings over from an older phone. The menu has no console for them any more, so they go before it opens. */
    static void forget(Store s) {
        String root = "/rootfs/home/xuser"; Set<String> gone = new HashSet<String>();
        try (Util.Hold h = s.hold()) {
            for (String[] f : new String[][] {{"library", "games"}, {"recent", "list"}}) { String t = Util.read(new File(s.ctx.getFilesDir(), f[0] + ".json")); if (t == null || !t.contains("windows") && !t.contains("rootfs")) continue;       // a large library is only taken apart when there is a reason
                JSONObject o = s.load(f[0]); JSONArray a = o.optJSONArray(f[1]), left = new JSONArray(); for (int i = 0; a != null && i < a.length(); i++) { JSONObject g = a.optJSONObject(i); if (g != null && (g.optString("s").equals("windows") || g.optString("p").contains(root))) gone.add(g.optString("p")); else left.put(a.get(i)); } if (a != null && left.length() < a.length()) s.save(f[0], o.put(f[1], left)); }
            JSONObject set = s.settings(); boolean less = false; for (String k : new String[] {"favs", "folders"}) { JSONArray a = set.optJSONArray(k), left = new JSONArray(); for (int i = 0; a != null && i < a.length(); i++) { String p = a.optString(i); if (!p.contains(root) && !gone.contains(p) && !(k.equals("favs") && Util.ext(p).matches("exe|msi|bat"))) left.put(a.get(i)); } if (a != null && left.length() < a.length()) { set.put(k, left); less = true; } } if (less) s.save("settings", set);
            for (String n : new String[] {"running", "lasterror"}) if (s.load(n).optString("sys").equals("windows")) s.delete(n);
            s.delete("wingames"); s.delete("winsetups"); } catch (JSONException e) { } }
    private Leftover() {}
}
