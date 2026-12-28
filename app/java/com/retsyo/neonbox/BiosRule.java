package com.retsyo.neonbox;

import java.io.*;
import java.util.*;

/** Decides whether an engine has the BIOS files it needs. No Android code here, so tests run on a PC. */
final class BiosRule {
    /**
     * @param all      every one of these must exist
     * @param any      when not empty, one of these is enough
     * @param byRegion disc region to the one file that region needs; only used when the region is known
     * @param have     the files that exist
     */
    static boolean ready(List<String> all, List<String> any, Map<String, String> byRegion, String region, Set<String> have) {
        for (String b : all) if (!have.contains(b)) return false;
        String need = region.isEmpty() ? null : byRegion.get(region);
        if (need != null) return have.contains(need);
        if (any.isEmpty()) return true;
        for (String b : any) if (have.contains(b)) return true;
        return false;
    }

    /** "jp", "west" or "" when unknown. Reads the Saturn disc header, or the tag in the file name when the image is compressed. */
    static String saturnRegion(File f) {
        String area = saturnArea(f);
        if (area != null) for (char c : ORDER.toCharArray()) if (area.indexOf(c) >= 0) return c == 'J' || c == 'T' ? "jp" : "west";
        String n = f.getName().toLowerCase(Locale.ROOT); boolean jp = n.matches(".*[\\(\\[][^\\)\\]]*\\b(japan|jp|jpn|j|asia)\\b.*"), west = n.matches(".*[\\(\\[][^\\)\\]]*\\b(usa|us|u|europe|eu|e|brazil)\\b.*");
        return jp == west ? "" : jp ? "jp" : "west";
    }
    /** Beetle Saturn takes the first match in this order when a disc allows several regions (disc.c, region_strings). */
    static final String ORDER = "UJKEBTAL";

    private static String saturnArea(File f) {
        String e = Util.ext(f.getName()); File data = f;
        if (e.equals("cue")) { data = null; for (String r : Scan.references(f, "cue")) { File d = new File(f.getParentFile(), r); if (d.exists()) { data = d; break; } } }
        else if (e.equals("ccd")) data = new File(f.getParentFile(), Util.stem(f.getName()) + ".img");
        else if (!e.equals("iso")) return null;
        if (data == null || !data.exists()) return null;
        try { RandomAccessFile r = new RandomAccessFile(data, "r"); try { byte[] b = new byte[(int) Math.min(r.length(), 512)]; r.readFully(b); String s = new String(b, "ISO-8859-1"); int at = s.indexOf("SEGA SEGASATURN"); return at < 0 || at + 0x50 > s.length() ? null : s.substring(at + 0x40, at + 0x50); } finally { r.close(); } } catch (IOException x) { return null; }
    }
}
