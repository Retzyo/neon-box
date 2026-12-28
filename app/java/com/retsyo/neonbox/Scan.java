package com.retsyo.neonbox;

import java.io.*;
import java.util.*;

/** Finds games and works out which console each belongs to. Free of Android classes for testing. */
final class Scan {
    static final class Sys { String id; Set<String> ext = new HashSet<String>(), disc = new HashSet<String>(), dirs = new HashSet<String>(); }
    static final class Game { String path, name, sys, art; long size; List<String> discs; }
    final List<Sys> systems; final Map<String, Sys> byId = new HashMap<String, Sys>(); private final Set<String> seen = new HashSet<String>(); final List<Game> games = new ArrayList<Game>(); int looked = 0; volatile boolean cancel;
    /** Updates and add-ons of Switch games. They are no games, but the engine wants to know where they are. */
    final List<String> addons = new ArrayList<String>(); private final Map<Game, String> unsure = new LinkedHashMap<Game, String>();
    Scan(List<Sys> s) { systems = s; for (Sys x : s) byId.put(x.id, x); }

    /** A folder deep inside "PS1" still belongs to PS1, even when the person picks only that inner folder. */
    void root(File d) { Sys h = null; for (File p = d.getParentFile(); p != null && h == null; p = p.getParentFile()) h = folderHint(p.getName()); walk(d, h, 0); settle(); }
    private static final int DEEP = 24;
    private Sys folderHint(String name) { String n = name.toLowerCase(Locale.ROOT).trim(); for (Sys s : systems) if (s.dirs.contains(n)) return s; String c = n.replaceAll("\\(.*?\\)|\\[.*?\\]", " ").replaceAll("[-_. ]+", " ").replaceAll("\\b(roms?|games?(?! ?(boy|gear|cube))|jogos?|isos?|emula(dor|dores|tor|tors)|consoles?|consolas?|de|do|da|dos|para|for|my|meus|sony|sega|microsoft)\\b", " ").replaceAll(" +", " ").trim(), j = c.replace(" ", ""); if (j.isEmpty()) return null; for (Sys s : systems) for (String x : s.dirs) if (x.equals(c) || x.replace(" ", "").equals(j)) return s; return null; }

    private void walk(File d, Sys hint, int depth) {
        if (depth > DEEP || cancel) return; String canon; try { canon = d.getCanonicalPath(); } catch (IOException e) { return; } if (!seen.add(canon)) return;
        Sys h = folderHint(d.getName()); if (h == null) h = hint; File[] l = d.listFiles(); if (l == null) return; Arrays.sort(l);
        Sys sw = byId.get("switch"); File cut = new File(d, "00"); if (sw != null && (h == sw || sw.ext.contains(Util.ext(d.getName()))) && cut.isFile() && SwitchFiles.look(cut).known) { cartridge(d, cut, sw, true); return; }        // a big game in pieces is one game
        if (new File(d, "PS3_GAME").isDirectory() && byId.containsKey("ps3")) { File ic = new File(d, "PS3_GAME/ICON0.PNG"); add(d, byId.get("ps3"), null, true); games.get(games.size() - 1).size = 0; if (ic.exists()) games.get(games.size() - 1).art = ic.getPath(); return; }        // a disc copied to a folder is one game
        Set<String> hidden = new HashSet<String>(); Map<String, List<File>> sets = new LinkedHashMap<String, List<File>>();
        boolean pics = false;       // shared storage is slow to ask, so covers are only looked for where there are pictures at all
        for (File f : l) { String n = f.getName(), e = Util.ext(n); pics |= e.equals("png") || e.equals("jpg") || e.equals("webp") || n.equalsIgnoreCase("images") || n.equalsIgnoreCase("covers"); if (e.equals("m3u") || e.equals("cue") || e.equals("gdi") || e.equals("ccd") || e.equals("mds")) for (String r : references(f, e)) hidden.add(r.toLowerCase(Locale.ROOT)); }
        for (File f : l) { if (f.getName().startsWith(".")) continue; if (f.isDirectory()) { if (!f.getName().equalsIgnoreCase("android") || depth > 0) walk(f, h, depth + 1); continue; } looked++; if (hidden.contains(f.getName().toLowerCase(Locale.ROOT))) continue;
            Sys s = classify(f, h); if (s == null) continue;
            if (f.getName().matches("(?i).*[\\(\\[](disc|disk|cd|disco) ?\\d.*") && s.disc.contains(Util.ext(f.getName())) && s.disc.contains("m3u") && !Util.ext(f.getName()).equals("m3u")) { String k = s.id + "|" + Util.title(f.getName()); if (!sets.containsKey(k)) sets.put(k, new ArrayList<File>()); sets.get(k).add(f); continue; }
            if (s == sw) cartridge(f, f, s, pics); else add(f, s, null, pics); }
        for (Map.Entry<String, List<File>> e : sets.entrySet()) { List<String> p = new ArrayList<String>(); for (File f : e.getValue()) p.add(f.getPath()); add(e.getValue().get(0), byId.get(e.getKey().substring(0, e.getKey().indexOf('|'))), p.size() > 1 ? p : null, pics); }
    }
    /** Updates and add-ons are no games. The id in the name tells, and the tickets in the file know better. A word like "DLC" only counts when the game is here too, and what nobody can tell stays in sight: the engine looks at it later (SwitchShelf), and its answer wins. */
    private void cartridge(File f, File start, Sys s, boolean pics) {
        String n = f.getName(), on = SwitchFiles.shelf(f.getParentFile().getName()), of = null; long id = SwitchFiles.id(n); char k = id == 0 ? SwitchFiles.UNSURE : SwitchFiles.kind(id); String[] hint = SwitchFiles.hint(n); if (hint != null) of = hint[1]; else if (on != null) of = "/" + SwitchFiles.title(n);
        if (k != SwitchFiles.GAME || of != null) { char in = SwitchFiles.look(start).kind(); if (in != SwitchFiles.UNSURE) { k = in; of = null; } } if (k == SwitchFiles.UPDATE || k == SwitchFiles.ADDON) { addons.add(start.getPath()); return; }
        add(f, s, null, pics); Game g = games.get(games.size() - 1); g.path = start.getPath(); g.size = SwitchFiles.size(start); if (of != null) unsure.put(g, of); }
    /** After every folder, because an update may lie far from its game. A file called only "update" belongs to the game beside it or one folder up, and so does one in a "DLC" folder next to a single game. */
    private void settle() { for (Iterator<Map.Entry<Game, String>> i = unsure.entrySet().iterator(); i.hasNext();) { Map.Entry<Game, String> e = i.next(); String of = e.getValue(), key = SwitchFiles.key(of); File at = new File(e.getKey().path).getParentFile(); if (at.getName().endsWith(".nsp")) at = at.getParentFile(); int up = 0; boolean here = false; for (Game g : games) { if (!g.sys.equals("switch") || unsure.containsKey(g)) continue; File b = new File(g.path).getParentFile(); boolean over = b.equals(at.getParentFile()); here |= key.isEmpty() ? over || b.equals(at) : key.equals(SwitchFiles.key(g.name)); if (over) up++; } if (here || of.startsWith("/") && up == 1) { games.remove(e.getKey()); addons.add(e.getKey().path); i.remove(); } } }
    private void add(File f, Sys s, List<String> discs, boolean pics) { Game g = new Game(); g.path = f.getPath(); g.name = s.id.equals("switch") ? SwitchFiles.title(f.getName()) : f.isDirectory() ? f.getName() : Util.title(f.getName()); if (discs == null && !s.disc.contains("m3u")) { java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)[\\(\\[](?:disc|disk|cd|disco) ?(\\d)").matcher(f.getName()); if (m.find()) g.name += " (" + m.group(1) + ")"; } g.sys = s.id; g.size = f.length(); g.discs = discs; File base = f.getParentFile(); String st = Util.stem(f.getName()); if (pics) for (String e : new String[] {".png", ".jpg", ".webp"}) { File a = new File(base, st + e); if (!a.exists()) a = new File(base, "images/" + st + e); if (!a.exists()) a = new File(base, "covers/" + st + e); if (a.exists()) { g.art = a.getPath(); break; } } games.add(g); }

    static List<String> references(File f, String e) { List<String> r = new ArrayList<String>(); if (e.equals("ccd") || e.equals("mds")) { String s = Util.stem(f.getName()); r.add(s + ".img"); r.add(s + ".sub"); r.add(s + ".mdf"); return r; } if (f.length() > 200000) return r; String t = Util.read(f); if (t == null) return r;
        for (String line : t.split("\r?\n")) { line = line.trim(); if (line.isEmpty() || line.startsWith("#")) continue; if (e.equals("m3u")) { String x = line.replace('\\', '/'); r.add(x.substring(x.lastIndexOf('/') + 1)); } else { int q = line.indexOf('"'); if (q >= 0) { int z = line.indexOf('"', q + 1); if (z > q) r.add(line.substring(q + 1, z)); } else if (e.equals("gdi")) { String[] p = line.split("\\s+"); if (p.length >= 5) r.add(p[4]); } else if (line.toUpperCase(Locale.ROOT).startsWith("FILE ")) { String[] p = line.split("\\s+"); if (p.length >= 2) r.add(p[1]); } } } return r; }

    Sys classify(File f, Sys hint) {
        String e = Util.ext(f.getName()); if (hint != null && (hint.ext.contains(e) || hint.disc.contains(e))) return hint;
        if (SwitchFiles.cut(f.getName())) return byId.get("switch"); for (Sys s : systems) if (s.ext.contains(e)) return s;
        if (e.equals("zip")) { Set<String> in = null; for (Sys s : systems) if ((hint == null || s == hint) && !s.ext.isEmpty() && CART.contains(s.id)) { if (in == null) in = Util.zipExts(f); if (!Collections.disjoint(in, s.ext)) return s; } return null; }
        if (e.equals("cue") || e.equals("iso") || e.equals("bin") || e.equals("img") || e.equals("ccd")) { if (e.equals("bin") || e.equals("img")) return null; String id = sniff(f, e); return id == null ? null : byId.get(id); }
        return null;
    }
    static final Set<String> CART = new HashSet<String>(Arrays.asList("nes", "snes", "n64", "gba", "nds", "md"));

    /** Reads the start of a disc image to tell the consoles apart. */
    static String sniff(File f, String e) {
        File data = f; if (e.equals("cue")) { data = null; for (String r : references(f, "cue")) { File d = new File(f.getParentFile(), r); if (d.exists()) { data = d; break; } } if (data == null) return null; } if (e.equals("ccd")) { data = new File(f.getParentFile(), Util.stem(f.getName()) + ".img"); if (!data.exists()) return null; }
        try { RandomAccessFile r = new RandomAccessFile(data, "r"); try { byte[] b = new byte[(int) Math.min(r.length(), 0x12000)]; r.readFully(b); String s = new String(b, "ISO-8859-1");
                if (s.contains("SEGA SEGASATURN")) return "saturn"; if (s.contains("SEGADISCSYSTEM") || s.contains("SEGABOOTDISC")) return "md"; if (s.contains("SEGA SEGAKATANA")) return "dc"; if (s.contains("PlayStation3") || s.contains("PS3VOLUME")) return "ps3";
                if (r.length() > 0x10014) { r.seek(0x10000); byte[] x = new byte[20]; r.readFully(x); if (new String(x, "ISO-8859-1").equals("MICROSOFT*XBOX*MEDIA")) return "xbox"; }
                for (long off : new long[] {0x18310000L, 0xFDA0000L, 0x2090000L + 0x10000L}) if (r.length() > off + 20) { r.seek(off); byte[] x = new byte[20]; r.readFully(x); if (new String(x, "ISO-8859-1").equals("MICROSOFT*XBOX*MEDIA")) return "xbox"; }
                if (s.contains("PLAYSTATION")) { boolean raw = b.length > 16 && b[0] == 0 && (b[1] & 255) == 255; return r.length() > 760L * 1024 * 1024 || (!raw && r.length() % 2048 == 0 && find(r, "BOOT2")) || (raw && find(r, "BOOT2")) ? "ps2" : "psx"; } }
            finally { r.close(); } } catch (Exception x) { }
        return null;
    }
    private static boolean find(RandomAccessFile r, String w) throws IOException { byte[] b = new byte[1 << 20]; long max = Math.min(r.length(), 6L << 20); for (long p = 0; p < max; p += b.length - 16) { r.seek(p); int n = r.read(b); if (n <= 0) break; if (new String(b, 0, n, "ISO-8859-1").contains(w)) return true; } return false; }
}
