package com.retsyo.neonbox;

import android.content.Context;
import org.json.*;
import java.io.File;
import java.util.*;

/** Settings and paths, shared by the menu process and the game process through small files. */
final class Store {
    final File root, bios, saves, states, drivers, cache, logs; final Context ctx; private static JSONObject catalog;
    Store(Context c) { ctx = c.getApplicationContext(); File ext = ctx.getExternalFilesDir(null); root = ext != null ? ext : ctx.getFilesDir(); bios = dir(new File(root, "system")); saves = dir(new File(root, "saves")); states = dir(new File(root, "states")); logs = dir(new File(root, "logs")); drivers = dir(new File(ctx.getFilesDir(), "drivers")); cache = dir(new File(ctx.getCacheDir(), "games")); }
    private static File dir(File f) { f.mkdirs(); return f; }
    private File file(String n) { return new File(ctx.getFilesDir(), n + ".json"); }
    JSONObject load(String n) { String s = Util.read(file(n)); if (s != null) try { return new JSONObject(s); } catch (JSONException e) { } return new JSONObject(); }
    boolean save(String n, JSONObject o) { return Util.write(file(n), o.toString()); }
    void delete(String n) { file(n).delete(); }

    JSONObject settings() { return load("settings"); }
    /** Around "read, change one thing, write back": the menu and the game share these files. */
    Util.Hold hold() { return new Util.Hold(new File(ctx.getFilesDir(), "settings.lock")); }
    void set(String k, Object v) { try (Util.Hold h = hold()) { JSONObject o = settings(); try { o.put(k, v); } catch (JSONException e) { } save("settings", o); } }

    synchronized JSONObject catalog() { if (catalog == null) try { java.io.InputStream in = ctx.getAssets().open("systems.json"); try { catalog = new JSONObject(new String(Util.all(in), "UTF-8")); } finally { in.close(); } } catch (Exception e) { throw new RuntimeException(e); } return catalog; }
    JSONObject system(String id) { JSONArray a = catalog().optJSONArray("systems"); for (int i = 0; i < a.length(); i++) if (id.equals(a.optJSONObject(i).optString("id"))) return a.optJSONObject(i); return null; }
    static List<String> list(JSONArray a) { List<String> l = new ArrayList<String>(); if (a != null) for (int i = 0; i < a.length(); i++) l.add(a.optString(i)); return l; }

    /** The system file with this name, for whatever console it is. */
    JSONObject bios(String name) { JSONArray a = catalog().optJSONArray("systems"); for (int i = 0; i < a.length(); i++) { JSONArray l = a.optJSONObject(i).optJSONArray("bios"); for (int k = 0; l != null && k < l.length(); k++) if (l.optJSONObject(k).optString("f").equalsIgnoreCase(name)) return l.optJSONObject(k); } return null; }
    File biosFile(JSONObject b) { return new File(b.has("dir") ? new File(bios, b.optString("dir")) : bios, b.optString("f")); }
    boolean hasBios(JSONObject sys, String name) { JSONArray b = sys.optJSONArray("bios"); if (b != null) for (int i = 0; i < b.length(); i++) if (name.equals(b.optJSONObject(i).optString("f"))) return biosFile(b.optJSONObject(i)).length() > 0; return new File(bios, name).length() > 0; }

    /** The engine for a console: the user's choice when it can run, otherwise the best one for this phone. The game may be null. */
    JSONObject core(JSONObject sys, int tier, String game) { return core(sys, tier, game, settings()); }
    /** The same with the settings already read, for a screen that asks about many games at once. */
    JSONObject core(JSONObject sys, int tier, String game, JSONObject set) {
        JSONArray c = sys.optJSONArray("cores"); if (c == null || c.length() == 0) return null;
        String want = set.optString("core." + sys.optString("id"), ""), region = region(sys, game);
        for (int i = 0; i < c.length(); i++) if (want.equals(c.optJSONObject(i).optString("id")) && coreReady(sys, c.optJSONObject(i), region)) return c.optJSONObject(i);
        for (int i = 0; i < c.length(); i++) { JSONObject x = c.optJSONObject(i); if (!x.optBoolean("accurate") && x.optInt("minTier", 0) <= tier && coreReady(sys, x, region)) return x; }
        // Nothing is ready. Prefer an engine that is at least in this app, so the player is told which file is missing.
        for (int i = c.length() - 1; i >= 0; i--) if (coreFile(c.optJSONObject(i)).exists()) return c.optJSONObject(i);
        return c.optJSONObject(c.length() - 1);
    }
    private static String region(JSONObject sys, String game) { return game != null && sys.optString("id").equals("saturn") ? BiosRule.saturnRegion(new File(game)) : ""; }
    boolean coreReady(JSONObject sys, JSONObject core) { return coreReady(sys, core, ""); }
    private boolean coreReady(JSONObject sys, JSONObject core, String region) {
        return coreFile(core).exists() && biosReady(sys, core, region); }
    /** An engine that has everything but its BIOS would only say that it cannot read the game, so this is asked before it starts. */
    boolean hasFiles(JSONObject sys, JSONObject core, String game) { return biosReady(sys, core, region(sys, game)); }
    private boolean biosReady(JSONObject sys, JSONObject core, String region) {
        List<String> all = list(core.optJSONArray("bios")), any = list(core.optJSONArray("biosAny")); Map<String, String> by = new HashMap<String, String>();
        JSONObject r = core.optJSONObject("biosRegion"); if (r != null) for (Iterator<String> i = r.keys(); i.hasNext();) { String k = i.next(); by.put(k, r.optString(k)); }
        Set<String> have = new HashSet<String>(); for (String b : all) if (hasBios(sys, b)) have.add(b); for (String b : any) if (hasBios(sys, b)) have.add(b); for (String b : by.values()) if (hasBios(sys, b)) have.add(b);
        return BiosRule.ready(all, any, by, region, have);
    }
    File coreFile(JSONObject core) { if (core.has("so")) return new File(ctx.getApplicationInfo().nativeLibraryDir, core.optString("so")); return new File(ctx.getApplicationInfo().nativeLibraryDir, "libcore_" + core.optString("lib", core.optString("id")) + ".so"); }
}
