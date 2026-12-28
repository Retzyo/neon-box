package com.retsyo.neonbox;

import java.io.*;
import java.util.*;

/** What the PlayStation 2 and 3 engines are told before a game starts. No Android classes. */
final class PsTune {
    /** The PlayStation 3 engine's name for each choice in our menu. */
    private static final String[][] PS3 = {{"spu", "Core@@SPU Block Size"}, {"limit", "Video@@Frame limit"}, {"shader", "Video@@Shader Mode"}, {"rsx", "Video@@Multithreaded RSX"}, {"zcull", "Video@@Relaxed ZCULL Sync"}, {"wcb", "Video@@Write Color Buffers"}};
    /** The shader interpreter does not build on Adreno and can end the game before its first picture (ARMSX3, Settings.kt), so effects wait for their own shader instead. */
    static final String SHADER = "Async Recompiler (multi-threaded)", INTERPRETER = "Async Recompiler with Shader Interpreter";

    private static String get(Map<String, String> kv, String k, String d) { String v = kv.get("opt." + k); return v == null || v.isEmpty() ? d : v; }
    private static String on(Map<String, String> kv, String k) { return get(kv, k, "0").equals("1") ? "true" : "false"; }
    private static String quote(String s) { return '"' + s.replace("\\", "\\\\").replace("\"", "\\\"") + '"'; }

    /** Saved states cost the SPUs speed the whole time, so they are there only when asked for. Without a limit the engine takes video memory until the phone, whose memory it is, has none left. */
    static boolean states(Map<String, String> kv) { return get(kv, "states", "0").equals("1"); }
    static LinkedHashMap<String, String> ps3(Map<String, String> kv, long ramMb) {
        LinkedHashMap<String, String> m = new LinkedHashMap<String, String>(); m.put("Video@@Resolution Scale", get(kv, "scale", "100")); m.put("Video@@Frame limit", quote(get(kv, "limit", "Auto"))); m.put("Video@@Shader Mode", quote(get(kv, "shader", SHADER))); m.put("Core@@SPU Block Size", quote(get(kv, "spu", "Safe")));
        m.put("Video@@Multithreaded RSX", on(kv, "rsx")); m.put("Video@@Relaxed ZCULL Sync", on(kv, "zcull")); m.put("Video@@Write Color Buffers", on(kv, "wcb")); m.put("Video@@Vulkan@@VRAM allocation limit (MB)", ramMb > 10000 ? "3072" : "2048"); m.put("Savestate@@Compatible Savestate Mode", "" + states(kv)); m.put("Audio@@Master Volume", "0".equals(kv.get("audio")) ? "0" : "100"); return m; }

    static Set<String> chosen(Map<String, String> kv) { Set<String> s = new TreeSet<String>(); for (String[] p : PS3) if (!get(kv, p[0], "").isEmpty()) s.add(p[1]); return s; }
    /** Lays out the settings single games need, one file a game, where the engine looks for them. It puts them over everything else, so what the person chose is left out. */
    static void games(String list, File dir, Set<String> chosen) throws IOException {
        File note = new File(dir, "neonbox"); String now = Integer.toHexString(list.hashCode()) + " " + chosen; if (now.equals(Util.read(note))) return; File[] had = dir.listFiles(); if (had != null) for (File f : had) f.delete(); dir.mkdirs();
        for (String line : list.split("\n")) { String[] p = line.split("\t"); if (!p[0].matches("[A-Z0-9]{8,12}")) continue; StringBuilder y = new StringBuilder(); String[] in = {}; for (int i = 1; i < p.length; i++) { int e = p[i].indexOf('='); String key = p[i].substring(0, Math.max(0, e)); if (e < 0 || chosen.contains(key)) continue; String[] at = key.split("@@"); boolean same = true; for (int k = 0; k < at.length - 1; k++) { same = same && k < in.length - 1 && in[k].equals(at[k]); if (!same) indent(y, k).append(at[k]).append(":\n"); } indent(y, at.length - 1).append(at[at.length - 1]).append(": ").append(p[i].substring(e + 1)).append('\n'); in = at; } if (y.length() > 0) Util.write(new File(dir, p[0] + ".yml"), y.toString()); }
        Util.write(note, now); }
    private static StringBuilder indent(StringBuilder b, int n) { for (int i = 0; i < n; i++) b.append("  "); return b; }

    /** -3 to 3. "auto" starts at the console's own speed, and the engine lowers it while the phone cannot keep up. */
    static int rate(String v) { try { return Math.max(-3, Math.min(3, Integer.parseInt(v))); } catch (NumberFormatException e) { return 0; } }
    /** Section, key, type, value. The engine turns its full log on by itself; nobody reads it here, and it costs time in games that say much. Threads: 0 lets the engine measure what suits this phone. */
    static List<String[]> ps2(Map<String, String> kv) {
        List<String[]> l = new ArrayList<String[]>(); String r = get(kv, "eerate", "0"), hacks = "EmuCore/Speedhacks"; for (String k : new String[] {"EnableVerbose", "EnableSystemConsole", "EnableFileLogging"}) l.add(new String[] {"Logging", k, "bool", "false"});
        l.add(new String[] {hacks, "EECycleRate", "int", "" + rate(r)}); l.add(new String[] {hacks, "DynamicEECycleRate", "bool", "" + r.equals("auto")}); l.add(new String[] {hacks, "EECycleSkip", "int", "" + rate(get(kv, "eeskip", "0"))}); l.add(new String[] {hacks, "VU1ThreadChoice", "int", "0"}); l.add(new String[] {hacks, "IOPThreadChoice", "int", "0"}); l.add(new String[] {"EmuCore/CPU/Recompiler", "EnableVUAot", "bool", "true"}); return l; }
    private PsTune() {}
}
