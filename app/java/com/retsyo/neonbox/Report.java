package com.retsyo.neonbox;

import java.io.*;
import java.util.regex.*;

/** What a problem report may say, and when a game counts as black. The report leaves the phone, so everything of the person or their console is taken out here. No Android classes. */
final class Report {
    private static final Pattern SECRET = Pattern.compile("(?i)(key|kek|ticket|seed|secret|token|cert|password)"), LONG = Pattern.compile("(?<![0-9A-Za-z])(?:0x)?[0-9A-Fa-f]{16,}(?![0-9A-Za-z])");
    private static final String[][] OUT = {
        {"(?i)content://[^\\s'\"|]*(?:/|%2F)", "…/"}, {"/(?:storage|sdcard|data|mnt)/.*/", "…/"}, {"/(?:storage|sdcard|data|mnt)/[^'\"|<>\\s]+", "…"},        // a path keeps only its last name
        {"(?i)\\b(user_?name|nickname)(\\s*[=:]\\s*)('[^']*'|\"[^\"]*\"|\\S+)", "$1$2<name>"}, {"(?i)\\b(serial(?:[_ ](?:number|no))?)(\\s*[=:]\\s*)[^\\s,;]+", "$1$2<hidden>"},
        {"(?i)\\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\b", "<id>"}, {"(?i)(build_id=)([0-9a-f]{16})[0-9a-f]*", "$1$2…"}, {"(?<![0-9A-Za-z])(?:0x)?[0-9A-Fa-f]{20,}(?![0-9A-Za-z])", "<id>"},
        {"[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+", "<mail>"}, {"(?i)\\b(?:[0-9a-f]{2}:){5}[0-9a-f]{2}\\b", "<address>"}, {"(?<![\\d.])(?:\\d{1,3}\\.){3}\\d{1,3}(?![\\d.])", "<address>"}};
    private static final Pattern[] FIND = new Pattern[OUT.length]; static { for (int i = 0; i < OUT.length; i++) FIND[i] = Pattern.compile(OUT[i][0]); }

    /** Line by line. A line that names a key and holds long hexadecimal digits goes as a whole. */
    static String clean(String t) {
        StringBuilder b = new StringBuilder(t.length()); int at = 0; while (at < t.length()) {
            int e = t.indexOf('\n', at); boolean end = e < 0; String l = t.substring(at, end ? t.length() : e); at = end ? t.length() : e + 1; if (l.endsWith("\r")) l = l.substring(0, l.length() - 1);
            if (LONG.matcher(l).find() && SECRET.matcher(l).find()) l = "[left out: a line about keys]"; else for (int i = 0; i < FIND.length; i++) l = FIND[i].matcher(l).replaceAll(OUT[i][1]);
            b.append(l); if (!end) b.append('\n'); } return b.toString(); }

    /** The beginning and the end of a log, in whole lines: the engine may write 100 MB. */
    static String cut(File f, int head, int tail) {
        try { RandomAccessFile r = new RandomAccessFile(f, "r"); try { long n = r.length(); if (n <= head + (long) tail) { byte[] b = new byte[(int) n]; r.readFully(b); return new String(b, "UTF-8"); }
            byte[] a = new byte[head], z = new byte[tail]; r.readFully(a); r.seek(n - tail); r.readFully(z); String x = new String(a, "UTF-8"), y = new String(z, "UTF-8"); return x.substring(0, x.lastIndexOf('\n') + 1) + "[" + ((n - head - tail) >> 10) + " KB left out]\n" + y.substring(y.indexOf('\n') + 1); } finally { r.close(); } } catch (IOException e) { return ""; } }
    static String last(String log, int n) { String[] l = log.split("\n"); StringBuilder b = new StringBuilder(); for (int i = l.length - 1; i >= 0 && n > 0; i--) if (!l[i].trim().isEmpty()) { b.insert(0, b.length() == 0 ? l[i] : l[i] + "\n"); n--; } return b.toString(); }

    /** Asked once a second while a game runs. Says once that nothing was ever seen, after a full minute in which no shader was being built either. */
    static final class Watch { volatile boolean seen; private int n; boolean dark(int building) { return !seen && building == 0 && ++n == 60; } }
    static boolean black(int[] pixels) { for (int p : pixels) if ((p >> 16 & 255) > 16 || (p >> 8 & 255) > 16 || (p & 255) > 16) return false; return true; }
    private Report() {}
}
