package com.retsyo.neonbox;

import java.io.*;
import java.nio.*;
import java.nio.file.Files;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Tells Switch games from their updates and add-ons, by the name of a file and by the part of it that lies open. No Android classes, so tests can run it. */
final class SwitchFiles {
    // ---- the 16 digits every game has ----
    static final char GAME = 'g', UPDATE = 'u', ADDON = 'd', UNSURE = '?'; private static final Pattern ID = Pattern.compile("(?<![0-9A-Za-z])(?:0[xX])?(0[0-9A-Fa-f]{15})(?![0-9A-Za-z])");
    /** 0 when there is none in the name. */
    static long id(String name) { Matcher m = ID.matcher(name); return m.find() ? Long.parseLong(m.group(1), 16) : 0; }
    /** ...ABCD12340000 is a game, ...ABCD12340800 its update, and ...ABCD12341000 up to ...ABCD123417FF are its add-ons (Eden: GetUpdateTitleID, GetAOCID). */
    static char kind(long id) { return (id & 0x1000) != 0 ? ADDON : (id & 0x800) != 0 ? UPDATE : GAME; }
    /** The game that an update or an add-on is for. */
    static long base(long id) { return id & ~0x1FFFL; }
    static String hex(long id) { return String.format("%016X", id); }

    // ---- names ----
    private static final String UP = "upd|updates?|upgrades?|patch(?:es)?|parches?|atualiza(?:[çc][ãa]o|[çc][õo]es)|actualizaci(?:[óo]n|ones)|mises? [àa] jour|maj|aggiornament[oi]|aktualisierung(?:en)?|aktualizacj[ae]|обновлени[ея]", UP2 = "アップデート|更新(?:データ)?|업데이트",
        MORE = "dlcs?|add-?ons?|season pass|expansion pass|complementos?|conte[úu]dos? adiciona(?:l|is)|contenidos? adicional(?:es)?|contenus? additionnels?|contenut[oi] aggiuntiv[oi]|zusatzinhalte?|дополнени[ея]", MORE2 = "追加コンテンツ|追加内容|추가 ?콘텐츠";
    private static final Pattern WORD = Pattern.compile("(?iu)(?:(?<![\\p{L}\\p{N}])(?:(" + UP + ")|(" + MORE + "))(?!\\p{L})|(" + UP2 + ")|(" + MORE2 + "))"),
        // "Game + Update + DLC" and "Game with all DLC" have the game in them
        WITH = Pattern.compile("(?iu)(?:[+&/]|(?:^|[\\s\\p{Punct}])(?:with|incl\\w*|inkl\\w*|com|con|avec|mit|and|e|y|et|und|all|todos? os|todas? as))[\\s\\p{Punct}\\d]*$"), AND = Pattern.compile("(?iu)^[\\sv\\d.]*(?:[+&/]|(?:and|e|y|et|und)\\s+(?:" + UP + "|" + MORE + "))"),
        TAIL = Pattern.compile("(?iu)[\\s\\-–—.,~]*(?<![\\p{L}\\p{N}])(?:v\\d+(?:\\.\\d+)*|\\d+\\.\\d+\\.\\d+(?:\\.\\d+)*|ns[pz]|xc[iz]|nro|nsw(?:-\\w+)?|eshop|\\d+(?:[.,]\\d+)?\\s?[gm]i?b)\\s*$");
    private static String words(String file) { String s = Normalizer.normalize(file.replaceAll("(?i)\\.(ns[pz0]|xc[iz0]|nro)$", ""), Normalizer.Form.NFC).replace('_', ' '); return s.indexOf(' ') < 0 && s.indexOf('.') != s.lastIndexOf('.') ? s.replaceAll("\\.(?!\\d)|(?<!\\d)\\.", " ") : s; }
    /** One line without the signs nobody types into a search. */
    static String plain(String s) { return s == null ? "" : s.replaceAll("[™®©]", "").replaceAll("[\\p{Cntrl}\\s\u00a0]+", " ").trim(); }
    /** "Star Rail Rider v0 [0100ABCD12340000] (USA) (5.2 GB).nsp" becomes "Star Rail Rider". */
    static String title(String file) { String w = words(file), s = ID.matcher(w).replaceAll(" ").replaceAll("[\\(\\[\\{【][^\\)\\]\\}】]*[\\)\\]\\}】]", " "); for (String t = ""; !t.equals(s);) { t = s; s = TAIL.matcher(s).replaceFirst(""); } s = plain(s.replaceAll("^[\\s\\-–—.,~]+|[\\s\\-–—,~:]+$", "")); return s.isEmpty() ? plain(w) : Util.title(s + ".nsp"); }
    /** What two spellings of one name have in common. */
    static String key(String title) { return Normalizer.normalize(title, Normalizer.Form.NFD).replaceAll("[^\\p{L}\\p{N}]+", "").toLowerCase(Locale.ROOT); }
    /** A word like "Update" or "DLC" behind the game's name, or in place of it: {"u" or "d", the name in front}. No more than a hint, and none at all for "DLC Hunter" or "Game + DLC". */
    static String[] hint(String file) { String s = words(file); Matcher m = WORD.matcher(s); if (!m.find()) return null; String to = s.substring(0, m.start()), on = s.substring(m.end()); if (WITH.matcher(to).find() || AND.matcher(on).find()) return null; to = to.replaceAll("[\\(\\[\\{【][^\\)\\]\\}】]*$", "").replaceAll("\\s[-–]\\s*\\d+\\s*$", ""); String t = to.replaceAll("[\\(\\[\\{【][^\\)\\]\\}】]*[\\)\\]\\}】]", "").replaceAll("[\\s\\p{Punct}–—]+", "").isEmpty() ? "" : title(to); if (t.isEmpty() && on.replaceAll("(?iu)v?\\d[\\d.]*|(?<!\\p{L})(?:packs?|pacote|paquete|bundle|switch|nsw|ns[pz]|xc[iz])(?!\\p{L})", "").matches("(?s).*\\p{L}.*")) return null; return new String[] {m.group(1) != null || m.group(3) != null ? "u" : "d", t}; }
    /** "u" or "d" for a folder that is called "Updates", "DLC", "Switch DLC" or "Updates e DLCs", null for any other. */
    static String shelf(String folder) { String s = words(folder); Matcher m = WORD.matcher(s); if (!m.find()) return null; return WORD.matcher(s).replaceAll(" ").replaceAll("(?iu)(?<!\\p{L})(?:switch|nintendo|nsw|ns|nsps?|xcis?|and|e|y|et|und|the|os|as|de|do|da|for|para|pour)(?!\\p{L})|\\P{L}", "").isEmpty() ? m.group(1) != null || m.group(3) != null ? "u" : "d" : null; }

    // ---- games that were cut to fit on a card ----
    /** "00", "01"... in a folder of their own, the way the engine reads them (Eden, GetGameFileFromPath: sixteen at most, counted in hex), or Game.xc0, Game.xc1... side by side. Any other file is its own only piece. */
    private static List<File> pieces(File f) { List<File> l = new ArrayList<File>(); String n = f.getName(); boolean in = n.equals("00"); if (!in && !cut(n)) { l.add(f); return l; } for (int i = 0; i < 16; i++) { File p = new File(f.getParentFile(), in ? String.format("%02X", i) : n.substring(0, n.length() - 1) + i); if (!p.isFile()) break; l.add(p); } return l; }
    static boolean cut(String name) { return Util.ext(name).matches("xc0|ns0"); }
    static long size(File f) { long n = 0; for (File p : pieces(f)) n += p.length(); return n; }
    /** The path the engine wants for a game. It knows nothing of Game.xc0, so links called 00, 01... stand in for the pieces, in a folder of the app's own because the shared one takes no links. */
    static String open(File links, String path) { if (!cut(path)) return path; File d = new File(links, Util.key(path)); Util.deleteTree(d); d.mkdirs(); int i = 0; try { for (File p : pieces(new File(path))) Files.createSymbolicLink(new File(d, String.format("%02X", i++)).toPath(), p.toPath()); return new File(d, "00").getPath(); } catch (IOException | RuntimeException e) { return path; } }

    // ---- what lies open in the file ----
    /** known: it is a Switch file at all. whole: nothing is missing, and nothing in it would bring the engine down. id: the game it is, or is for; 0 when it does not say. */
    static final class Look { boolean known, whole; long id; private int metas; private boolean home; private final List<String> names = new ArrayList<String>(); private final List<long[]> places = new ArrayList<long[]>(); private final Set<Long> ids = new LinkedHashSet<Long>();
        /** By the tickets, whose names start with the id of what they open. Without one for every part nobody can say what the others are. */
        char kind() { if (home) return GAME; boolean up = false; for (long i : ids) { if (SwitchFiles.kind(i) == GAME) return GAME; up |= SwitchFiles.kind(i) == UPDATE; } return ids.isEmpty() || ids.size() < metas ? UNSURE : up ? UPDATE : ADDON; } }
    /** The id of a game by its tickets, else by the name of its file; 0 when neither says it. */
    static long game(File f) { long id = look(f).id; return id != 0 ? id : id(f.getName()); }
    static Look look(File f) { Look k = new Look(); try { List<File> p = pieces(f); long size = 0; for (File x : p) size += x.length(); byte[] h = read(p, 0, 0x140); String top = new String(h, "ISO-8859-1");
            if (top.startsWith("NRO0", 0x10)) { k.known = k.home = true; k.whole = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN).getInt(0x18) <= size; return k; }
            if (top.startsWith("PFS0")) { k.known = true; k.whole = table(p, 0, size, k) >= 0; }
            else { long front = 0; if (!top.startsWith("HEAD", 0x100)) { front = 0x1000; h = read(p, front, 0x140); if (!new String(h, "ISO-8859-1").startsWith("HEAD", 0x100)) return k; } k.known = true; if (h.length < 0x140) return k; long at = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN).getLong(0x130); if (at < 0 || at > size) return k; long in = table(p, front + at, size, new Look()); k.whole = in > 0 && table(p, in, size, k) >= 0; }
            for (long i : k.ids) if (k.id == 0 || SwitchFiles.kind(i) == GAME) k.id = base(i); } catch (IOException e) { } return k; }
    /** The table in front of an NSP (PFS0) or of a part of a cartridge (HFS0): how many files, where each one lies, what it is called. The engine believes every number in it and goes down with a wrong one. Gives back where the part "secure" lies, 0 when there is none, -1 when something is not right. */
    private static long table(List<File> p, long at, long size, Look k) throws IOException { byte[] h = read(p, at, 16); String m = new String(h, "ISO-8859-1"); boolean card = m.startsWith("HFS0"); if (h.length < 16 || !card && !m.startsWith("PFS0")) return -1; ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN); int n = b.getInt(4), text = b.getInt(8), each = card ? 0x40 : 0x18, from = 16 + n * each; if (n <= 0 || n > 0xFFFF || text <= 0 || text > 8 << 20) return -1; byte[] t = read(p, at, from + text); if (t.length < from + text) return -1; b = ByteBuffer.wrap(t).order(ByteOrder.LITTLE_ENDIAN); long secure = 0, room = size - at - from - text;
        for (int i = 0; i < n; i++) { long off = b.getLong(16 + i * each), len = b.getLong(24 + i * each); int s = b.getInt(32 + i * each), e = s; if (off < 0 || len < 0 || off > room || len > room - off || s < 0 || s >= text) return -1; while (e < text && t[from + e] != 0) e++; String x = new String(t, from + s, e - s, "UTF-8"); k.names.add(x); k.places.add(new long[] {at + from + text + off, len}); if (x.endsWith(".cnmt.nca")) k.metas++; else if (x.matches("(?i)[0-9a-f]{32}\\.tik")) k.ids.add(Long.parseLong(x.substring(0, 15), 16) << 4 | Character.digit(x.charAt(15), 16)); else if (x.equals("secure")) secure = at + from + text + off; } return secure; }
    private static byte[] read(List<File> p, long at, int n) throws IOException { byte[] b = new byte[n]; int got = 0; for (File f : p) { long len = f.length(); if (at >= len) { at -= len; continue; } int m = (int) Math.min(n - got, len - at); RandomAccessFile r = new RandomAccessFile(f, "r"); try { r.seek(at); r.readFully(b, got, m); } finally { r.close(); } if ((got += m) == n) return b; at = 0; } return Arrays.copyOf(b, got); }

    // ---- is it still what the console wrote ----
    /** Percent done. False gives up. */
    interface Going { boolean on(int percent); }
    /** bad: the parts that differ. A part that was only repacked differs too, so this says "not the original", never "broken". */
    static final class Check { boolean cut; int parts; final List<String> bad = new ArrayList<String>(); boolean good() { return !cut && bad.isEmpty(); }
        @Override public String toString() { return cut ? "cut off: the file is shorter than it says" : parts == 0 ? "nothing in it can be compared" : bad.isEmpty() ? "all " + parts + " parts are the original ones" : bad.size() + " of " + parts + " parts differ from the original: " + bad.toString().replaceAll("[\\[\\]]", ""); } }
    /** Every part of a game carries the first half of its own SHA-256 as its name, so this needs no keys. Reads the whole file: a big game takes a while. Null when it is no game file, cannot be read or was given up. */
    static Check check(File f, Going go) { Look k = look(f); if (!k.known || k.home) return null; Check c = new Check(); if (c.cut = !k.whole) return c; List<File> p = pieces(f); long all = 0, done = 0; for (int i = 0; i < k.names.size(); i++) if (hashed(k.names.get(i))) all += k.places.get(i)[1];
        try { byte[] b = new byte[4 << 20]; for (int i = 0; i < k.names.size(); i++) { String n = k.names.get(i); if (!hashed(n)) continue; long at = k.places.get(i)[0], left = k.places.get(i)[1], len = left; java.security.MessageDigest d = java.security.MessageDigest.getInstance("SHA-256");
            for (File x : p) { long size = x.length(); if (at >= size) { at -= size; continue; } if (left == 0) break; RandomAccessFile r = new RandomAccessFile(x, "r"); try { r.seek(at); for (long here = Math.min(left, size - at); here > 0;) { int m = (int) Math.min(b.length, here); r.readFully(b, 0, m); d.update(b, 0, m); here -= m; left -= m; done += m; if (!go.on((int) (done * 100 / all))) return null; } } finally { r.close(); } at = 0; }
            byte[] h = d.digest(); StringBuilder s = new StringBuilder(); for (int j = 0; j < 16; j++) s.append(String.format("%02x", h[j])); c.parts++; if (!n.toLowerCase(Locale.ROOT).startsWith(s.toString())) c.bad.add(n.substring(0, 8) + " (" + (len >> 20) + " MB)"); } return c; } catch (IOException | java.security.NoSuchAlgorithmException e) { return null; } }
    private static boolean hashed(String n) { return n.matches("(?i)[0-9a-f]{32}\\.nca"); }
    private SwitchFiles() {}
}
