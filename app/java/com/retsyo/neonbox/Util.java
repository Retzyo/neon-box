package com.retsyo.neonbox;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.zip.*;

/** Plain file helpers. No Android classes here, so tests can run them on a PC. */
final class Util {
    static String read(File f) { try { return new String(bytes(f), StandardCharsets.UTF_8); } catch (IOException e) { return null; } }
    static byte[] bytes(File f) throws IOException { InputStream in = new FileInputStream(f); try { return all(in); } finally { in.close(); } }
    static byte[] all(InputStream in) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); copy(in, o); return o.toByteArray(); }
    static long copy(InputStream in, OutputStream out) throws IOException { return copy(in, out, Long.MAX_VALUE); }
    static long copy(InputStream in, OutputStream out, long max) throws IOException { byte[] b = new byte[1 << 16]; long t = 0; int n; while ((n = in.read(b)) > 0) { if ((t += n) > max) throw new IOException("too large"); out.write(b, 0, n); } return t; }

    /** Copies a file. The new one only appears when it is whole. */
    static void copy(File from, File to) throws IOException { File t = new File(to.getPath() + ".part"); boolean ok = false; try { InputStream i = new FileInputStream(from); try { OutputStream o = new FileOutputStream(t); try { copy(i, o); } finally { o.close(); } } finally { i.close(); } if (!t.renameTo(to)) throw new IOException("write"); ok = true; } finally { if (!ok) t.delete(); } }

    /** Either the old or the new content survives a crash, never half a file. Every writer has a half-written file of its own: the menu and the game are two processes. */
    static boolean write(File f, String s) { return write(f, s.getBytes(StandardCharsets.UTF_8)); }
    static boolean write(File f, byte[] b) {
        File d = f.getAbsoluteFile().getParentFile(), t = null; d.mkdirs();
        try { t = File.createTempFile("new.", "." + f.getName() + ".tmp", d); FileOutputStream o = new FileOutputStream(t); try { o.write(b); o.flush(); o.getFD().sync(); } finally { o.close(); } if (t.renameTo(f)) return true; } catch (IOException e) { }
        if (t != null) t.delete(); return false;
    }
    /** One at a time, in the menu and in the game: each reads a settings file, changes one thing and writes all of it back. The same thread may hold it twice. After two seconds it goes on without: a process that hangs must not take the other one with it. */
    static final class Hold implements AutoCloseable {
        private static final ReentrantLock HERE = new ReentrantLock(); private static RandomAccessFile file; private final boolean in;
        Hold(File f) { this(f, 2000); }
        Hold(File f, int ms) {
            long end = System.nanoTime() + ms * 1000000L; boolean got = false;
            try { got = HERE.tryLock(ms, TimeUnit.MILLISECONDS); if (got && HERE.getHoldCount() == 1) { f.getParentFile().mkdirs(); file = new RandomAccessFile(f, "rw"); while (file.getChannel().tryLock() == null && System.nanoTime() < end) Thread.sleep(4); } }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); } catch (IOException | RuntimeException e) { }
            in = got; }
        @Override public void close() { if (!in) return; if (HERE.getHoldCount() == 1 && file != null) { try { file.close(); } catch (IOException e) { } file = null; } HERE.unlock(); }       // closing the file lets the other process in
    }
    interface Progress { void at(long done, long total); }

    // ---- room on the phone ----
    /** What an installation leaves free, for saves and settings. */
    static long spare = 200L << 20;
    /** There is no room. more: how many bytes are missing. */
    static final class Full extends IOException { final long more; Full(long m) { super("no_space"); more = m; } }
    /** What may still be written in a folder, also in one that does not exist yet. */
    static long free(File at) { at = at.getAbsoluteFile(); while (!at.exists() && at.getParentFile() != null) at = at.getParentFile(); return at.getUsableSpace() - spare; }
    /** Asked before something big starts, because a phone that runs full in the middle leaves half of it behind. */
    static void room(File at, long need) throws IOException { long f = free(at); if (need > f) throw new Full(need - f); }
    /** -1 when a failure had nothing to do with room, otherwise how much is missing, 0 when nobody knows. Android says it in the middle of a longer sentence. */
    static long lacks(Throwable t) { for (int i = 0; t != null && i < 9; i++, t = t.getCause()) { if (t instanceof Full) return ((Full) t).more; String m = String.valueOf(t.getMessage()); if (m.equals("no_space") || m.contains("ENOSPC") || m.contains("EDQUOT") || m.contains("No space left")) return 0; } return -1; }
    static boolean full(Throwable t) { return lacks(t) >= 0; }
    /** "1.4 GB", rounded up. */
    static String size(long b, Locale l) { return b > 1000L << 20 ? String.format(l, "%.1f GB", Math.ceil(b * 10.0 / (1L << 30)) / 10) : Math.max(1, (b + (1 << 20) - 1) >> 20) + " MB"; }

    /** Puts a finished file or folder in the place of another one. The old one only steps aside until the new one stands. */
    static void swap(File fresh, File to) throws IOException { File old = new File(to.getPath() + ".old"); to.getParentFile().mkdirs(); heal(to); if (to.exists() && !to.renameTo(old)) throw new IOException("write"); if (!fresh.renameTo(to)) { old.renameTo(to); throw new IOException("write"); } deleteTree(old); }
    /** Ends a swap that was cut in the middle. */
    static void heal(File to) { File old = new File(to.getPath() + ".old"); if (!old.exists()) return; if (to.exists()) deleteTree(old); else old.renameTo(to); }
    /** Where a game keeps its own save. Every console has a folder, because "Sonic" exists on several of them, also on those that share an engine. The first time it starts from the save that older versions kept for all of them together. */
    static File sram(File saves, String sys, String game, String rom) { String n = stem(new File(game).getName()) + ".srm", x = ext(rom); File f = new File(new File(saves, x.matches("sms|gg|gb|gbc") ? x : sys), n), old = new File(saves, n); f.getParentFile().mkdirs(); if (!f.exists() && old.length() > 0) try { copy(old, f); } catch (IOException e) { } return f; }
    /** Links are removed, never followed: a clean-up must not reach what they point at. */
    static void deleteTree(File f) { File[] l = java.nio.file.Files.isSymbolicLink(f.toPath()) ? null : f.listFiles(); if (l != null) for (File x : l) deleteTree(x); f.delete(); }
    static String ext(String name) { int i = name.lastIndexOf('.'); return i < 0 ? "" : name.substring(i + 1).toLowerCase(Locale.ROOT); }
    static String stem(String name) { int i = name.lastIndexOf('.'); return i <= 0 ? name : name.substring(0, i); }
    /** "Chrono Quest (USA) [!] (Disc 1)" becomes "Chrono Quest". */
    static String title(String file) {
        String s = stem(file).replaceAll("\\s*[\\(\\[][^\\)\\]]*[\\)\\]]", "").replace('_', ' ').replaceAll("\\s+", " ").trim();
        if (s.matches("(?i).+, (the|a|an|o|os|as|le|la|der|die|das)( - .+)?")) { int c = s.lastIndexOf(", "); String rest = s.substring(c + 2); int d = rest.indexOf(" - "); String art = d < 0 ? rest : rest.substring(0, d); s = art + " " + s.substring(0, c) + (d < 0 ? "" : rest.substring(d)); }
        return s.isEmpty() ? stem(file) : s;
    }
    static String key(String path) { try { byte[] h = MessageDigest.getInstance("SHA-1").digest(path.getBytes(StandardCharsets.UTF_8)); StringBuilder b = new StringBuilder(); for (int i = 0; i < 8; i++) b.append(String.format("%02x", h[i] & 255)); return b.toString(); } catch (Exception e) { return Integer.toHexString(path.hashCode()); } }

    /** Unpacks one zip into dir. Refuses entries that try to leave it, and zip bombs. */
    static List<File> unzip(File zip, File dir, long maxBytes) throws IOException {
        List<File> out = new ArrayList<File>(); String root = dir.getCanonicalPath() + File.separator; long total = 0; dir.mkdirs();
        ZipInputStream z = new ZipInputStream(new BufferedInputStream(new FileInputStream(zip)));
        try { ZipEntry e; int count = 0; while ((e = z.getNextEntry()) != null) { if (++count > 2000) throw new IOException("too many files"); File f = new File(dir, e.getName()); if (!f.getCanonicalPath().startsWith(root)) throw new IOException("unsafe path"); if (e.isDirectory()) { f.mkdirs(); continue; }
                f.getParentFile().mkdirs(); OutputStream o = new BufferedOutputStream(new FileOutputStream(f)); try { byte[] b = new byte[65536]; int n; while ((n = z.read(b)) > 0) { total += n; if (total > maxBytes) throw new IOException("too large"); o.write(b, 0, n); } } finally { o.close(); } out.add(f); } }
        finally { z.close(); }
        return out;
    }
    /** Name of the first entry whose extension is in exts, or null. */
    static String zipEntry(File zip, Collection<String> exts) { try { ZipFile z = new ZipFile(zip); try { Enumeration<? extends ZipEntry> en = z.entries(); int n = 0; while (en.hasMoreElements() && n++ < 500) { ZipEntry e = en.nextElement(); if (!e.isDirectory() && exts.contains(ext(e.getName()))) return e.getName(); } } finally { z.close(); } } catch (Exception e) { } return null; }
    /** Every extension among the first entries, so that one look inside is enough to ask about many consoles. */
    static Set<String> zipExts(File zip) { Set<String> r = new HashSet<String>(); try { ZipFile z = new ZipFile(zip); try { Enumeration<? extends ZipEntry> en = z.entries(); int n = 0; while (en.hasMoreElements() && n++ < 500) { ZipEntry e = en.nextElement(); if (!e.isDirectory()) r.add(ext(e.getName())); } } finally { z.close(); } } catch (Exception e) { } return r; }
    static final long CARTRIDGE = 1L << 30;
    /** Extracts one named entry to dest (any folder in the entry name is ignored). No cartridge comes near the limit; a trap would. */
    static File unzipOne(File zip, String entry, File dir) throws IOException { ZipFile z = new ZipFile(zip); try { ZipEntry e = z.getEntry(entry); String n = entry.substring(entry.lastIndexOf('/') + 1); n = n.substring(n.lastIndexOf('\\') + 1); dir.mkdirs(); File f = new File(dir, n); if (f.length() == e.getSize() && f.length() > 0) return f; if (e.getSize() > CARTRIDGE) throw new IOException("too large"); boolean ok = false; InputStream in = z.getInputStream(e); OutputStream o = new FileOutputStream(f); try { copy(in, o, CARTRIDGE); ok = true; } finally { o.close(); in.close(); if (!ok) f.delete(); } return f; } finally { z.close(); } }
    /** What this app itself wrote to the system log, game process included. Android does not show an app anything else. */
    static String ownLog() { try { Process p = new ProcessBuilder("logcat", "-d", "-t", "3000").redirectErrorStream(true).start(); try { return new String(all(p.getInputStream()), StandardCharsets.UTF_8); } finally { p.destroy(); } } catch (IOException e) { return ""; } }
    /** Buffer for a w by h view with no more than this many lines on the short side; null when it already fits. */
    static int[] fit(int w, int h, int lines) { int side = Math.min(w, h); return lines <= 0 || side <= lines ? null : new int[] {Math.round((float) w * lines / side) & ~1, Math.round((float) h * lines / side) & ~1}; }
    /** Where a label of w by h stands in the upper right corner: in the middle of the strip beside the camera (band) when there is one, to the left of a camera that is in the way, and far enough in not to be cut by the round corner of the screen. */
    static int[] corner(int W, int w, int h, int gap, int band, int round, int[][] holes) {
        int y = Math.max(gap, (band - h) / 2), side = 2 * gap; if (y < round) side = Math.max(side, (int) Math.ceil(round - Math.sqrt((double) round * round - (double) (round - y) * (round - y)))); int x = W - side - w;
        for (int n = 0; n < holes.length; n++) for (int[] o : holes) if (o[0] < x + w + gap && o[2] > x - gap && o[1] < y + h + gap && o[3] > y - gap) x = o[0] - 2 * gap - w; return new int[] {Math.max(0, x), y}; }
    private Util() {}
}
