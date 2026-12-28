package com.retsyo.neonbox;

import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** A Switch backup that waits unpacked in Bios.IN: brings in what is new, and never puts a save over one of this phone without an answer. No Android classes, so tests can run it. */
final class Backup {
    static final String SAVES = "nand/user/save/0000000000000000", PLAYERS = "nand/system/save/8000000000000010/su/avators/profiles.dat"; private static final String ALL = "nand/user/save", SYSTEM = "nand/system/save", NOBODY = "00000000000000000000000000000000"; private static final int HEAD = 0x10, EACH = 0xC8, MOST = 8, SIZE = HEAD + MOST * EACH;
    private static byte[] list(File base) { try { byte[] b = Util.bytes(new File(base, PLAYERS)); if (b.length >= SIZE) return b; } catch (IOException e) { } return null; }
    /** A player's id is 16 bytes; the folder with this player's saves has them written backwards. */
    private static String player(byte[] list, int i) { StringBuilder s = new StringBuilder(); for (int k = 15; k >= 0; k--) s.append(String.format("%02X", list[HEAD + i * EACH + k] & 255)); return s.toString(); }
    private static List<String> players(File base) { List<String> l = new ArrayList<String>(); byte[] b = list(base); for (int i = 0; b != null && i < MOST; i++) if (!player(b, i).equals(NOBODY)) l.add(player(b, i)); return l; }
    /** Which player of this phone a player of the backup becomes. Every app makes up an id for its own player, and games use the first one, so the two first ones are the same person. Someone this phone knows already stays who they are. */
    private static Map<String, String> who(File in, File root) { Map<String, String> m = new HashMap<String, String>(); List<String> here = players(root), there = players(in); if (there.isEmpty()) for (File u : dirs(new File(in, SAVES))) if (!u.getName().equals(NOBODY)) there.add(u.getName()); if (!here.isEmpty() && !there.isEmpty() && !here.contains(there.get(0))) m.put(there.get(0), here.get(0)); return m; }
    /** The save of every game: where it is in the backup and where it goes. */
    private static List<String[]> saves(File in, File root) { List<String[]> l = new ArrayList<String[]>(); Map<String, String> who = who(in, root); for (File u : dirs(new File(in, SAVES))) for (File t : dirs(u)) { String to = who.get(u.getName()); l.add(new String[] {SAVES + "/" + u.getName() + "/" + t.getName(), SAVES + "/" + (to == null ? u.getName() : to) + "/" + t.getName()}); }
        for (File u : dirs(new File(in, ALL + "/account"))) for (File t : dirs(u)) alone(l, ALL + "/account/" + u.getName() + "/" + t.getName()); for (File t : dirs(new File(in, ALL + "/device"))) alone(l, ALL + "/device/" + t.getName()); return l; }        // where newer engines keep saves
    private static void alone(List<String[]> l, String p) { l.add(new String[] {p, p}); }

    /** Games that have one save here and another one in the backup. */
    static List<String> clashes(File root) { File in = new File(root, Bios.IN); List<String> r = new ArrayList<String>(); for (String[] s : saves(in, root)) { File a = new File(in, s[0]), b = new File(root, s[1]); if (any(a) && any(b) && !same(a, b)) r.add(s[0]); } return r; }
    /** Puts everything in its place. mine: where both have a save, the one of this phone stays. */
    static void merge(File root, boolean mine) throws IOException {
        File in = new File(root, Bios.IN); List<String[]> l = saves(in, root); for (File d : dirs(new File(in, SYSTEM))) if (!PLAYERS.startsWith(SYSTEM + "/" + d.getName() + "/")) l.add(new String[] {SYSTEM + "/" + d.getName(), SYSTEM + "/" + d.getName()}); join(in, root);
        for (String[] s : l) { File a = new File(in, s[0]), b = new File(root, s[1]); if (any(a) && (!any(b) || !mine && !same(a, b))) Util.swap(a, b); else Util.deleteTree(a); }
        File fw = new File(in, Bios.REGISTERED), reg = new File(root, Bios.REGISTERED); String[] have = reg.list(); if (have != null && have.length > 20) Util.deleteTree(fw); else if (fw.isDirectory()) Util.swap(fw, reg);
        for (String n : new String[] {"keys/prod.keys", "keys/title.keys"}) { File k = new File(in, n), to = new File(root, n); if (!k.isFile()) continue; Bios.Keys x = Bios.Keys.of(Util.bytes(k)); Map<String, String> m = n.contains("prod") ? x.prod : x.title; if (!m.isEmpty()) Bios.Keys.join(to, m); if (!m.isEmpty() || to.length() > 0) k.delete(); }
        move(in, root); drop(root); }
    static void drop(File root) { Util.deleteTree(new File(root, Bios.IN)); }
    /** After the phone went off in the middle of a merge. */
    static void heal(File root) { Util.heal(new File(root, Bios.REGISTERED)); List<File> l = dirs(new File(root, SAVES)); l.add(new File(root, SYSTEM)); for (File u : l) for (File t : dirs(u)) if (t.getName().endsWith(".old")) Util.heal(new File(u, Util.stem(t.getName()))); }
    /** How many keys a key file really holds. */
    static int keys(File f) { String s = Util.read(f); int n = 0; if (s != null) for (Matcher m = Pattern.compile("(?m)^\\s*\\w+\\s*=\\s*[0-9A-Fa-f]{32}").matcher(s); m.find();) n++; return n; }

    /** The backup's other players come along, with their names, as long as there is room for them. Without a list here the backup's one is taken as it is. */
    private static void join(File in, File root) throws IOException { byte[] here = list(root), there = list(in); if (here == null) { if (there == null) first(in); return; } Map<String, String> who = who(in, root); List<String> known = players(root); boolean more = false; for (int i = 0; there != null && i < MOST; i++) { String p = player(there, i); if (p.equals(NOBODY) || known.contains(p) || who.containsKey(p)) continue; for (int k = 0; k < MOST; k++) if (player(here, k).equals(NOBODY)) { System.arraycopy(there, HEAD + i * EACH, here, HEAD + k * EACH, EACH); more = true; break; } } if (more && !Util.write(new File(root, PLAYERS), here)) throw new IOException("write"); new File(in, PLAYERS).delete(); }
    /** Saves without a list of players, on a phone that has none either: the engine would make up a new player, and this one cannot see them. So the player whose saves they are gets a place in a list, under the name the engine gives. */
    private static void first(File in) throws IOException { for (File u : dirs(new File(in, SAVES))) { String n = u.getName(); if (n.equals(NOBODY) || !n.matches("[0-9A-Fa-f]{32}") || !any(u)) continue; byte[] b = new byte[SIZE]; for (int k = 0; k < 16; k++) b[HEAD + 15 - k] = b[HEAD + 31 - k] = (byte) Integer.parseInt(n.substring(2 * k, 2 * k + 2), 16); System.arraycopy(new byte[] {'E', 'd', 'e', 'n'}, 0, b, HEAD + 40, 4); if (!Util.write(new File(in, PLAYERS), b)) throw new IOException("write"); return; } }
    /** The rest goes file by file, and there the backup wins. */
    private static void move(File from, File to) throws IOException { File[] l = from.listFiles(); if (l != null) { if (to.isFile()) to.delete(); for (File f : l) move(f, new File(to, f.getName())); from.delete(); } else if (to.isDirectory()) Util.swap(from, to); else { to.getParentFile().mkdirs(); if (!from.renameTo(to)) throw new IOException("write"); } }
    private static List<File> dirs(File d) { List<File> r = new ArrayList<File>(); File[] l = d.listFiles(); if (l != null) for (File f : l) if (f.isDirectory()) r.add(f); Collections.sort(r); return r; }
    /** Names that start with a dot are the engine's own notes, not part of a save. */
    private static Set<String> names(File d) { Set<String> r = new TreeSet<String>(); String[] l = d.list(); if (l != null) for (String n : l) if (!n.startsWith(".")) r.add(n); return r; }
    private static boolean any(File f) { if (f.isFile()) return true; for (String n : names(f)) if (any(new File(f, n))) return true; return false; }
    private static boolean same(File a, File b) { if (a.isDirectory() != b.isDirectory()) return false; if (a.isDirectory()) { if (!names(a).equals(names(b))) return false; for (String n : names(a)) if (!same(new File(a, n), new File(b, n))) return false; return true; } if (a.length() != b.length()) return false; try { InputStream x = new FileInputStream(a), y = new FileInputStream(b); try { return same(x, y); } finally { x.close(); y.close(); } } catch (IOException e) { return false; } }

    // ---- the way out ----
    /** Every save of every player in one zip that Neon Box itself takes back like any other backup. No keys and no firmware in it. It only gets its name when it is whole. Gives back how many games' saves are in it; without any there is no file. */
    static int export(File root, File to, Util.Progress p) throws IOException {
        List<File> l = new ArrayList<File>(); int n = 0; for (String[] s : saves(root, root)) { File f = new File(root, s[0]); if (any(f)) { files(f, l); n++; } } if (n == 0) return 0; File who = new File(root, PLAYERS); if (who.isFile()) l.add(who); long all = 0, done = 0; for (File f : l) all += f.length(); Util.room(to, all); to.getParentFile().mkdirs(); File t = new File(to.getPath() + ".part"); boolean ok = false; int cut = root.getPath().length() + 1;
        try { ZipOutputStream z = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(t))); try { for (File f : l) { ZipEntry e = new ZipEntry(f.getPath().substring(cut)); e.setTime(f.lastModified()); z.putNextEntry(e); InputStream i = new FileInputStream(f); try { done += Util.copy(i, z); } finally { i.close(); } z.closeEntry(); if (p != null) p.at(done, all); } } finally { z.close(); }
            ZipFile z2 = new ZipFile(t); try { for (File f : l) { InputStream i = z2.getInputStream(z2.getEntry(f.getPath().substring(cut))), j = new FileInputStream(f); try { if (!same(i, j)) throw new IOException("write"); } finally { i.close(); j.close(); } } } finally { z2.close(); }        // read back, because this may be the only copy one day
            if (!t.renameTo(to)) throw new IOException("write"); ok = true; return n; } finally { if (!ok) t.delete(); } }
    private static void files(File d, List<File> l) { File[] x = d.listFiles(); if (x == null) return; Arrays.sort(x); for (File f : x) if (f.isDirectory()) files(f, l); else l.add(f); }
    private static boolean same(InputStream a, InputStream b) throws IOException { InputStream x = new BufferedInputStream(a, 1 << 16), y = new BufferedInputStream(b, 1 << 16); int c; while ((c = x.read()) == y.read()) if (c < 0) return true; return false; }
    private Backup() {}
}
