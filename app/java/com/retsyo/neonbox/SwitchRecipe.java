package com.retsyo.neonbox;

import java.util.*;

/** Settings the heavier Switch games start with. The per-game values were measured by the authors of eden-duo (GPL-3.0) and on a Snapdragon 865. No Android classes. */
final class SwitchRecipe {
    private static boolean in(String id, String... ids) { for (String s : ids) if (s.equalsIgnoreCase(id)) return true; return false; }
    /** fresh: for the newer engine, which knows two levels of accuracy (0, 1) and has the faults of these two shortcuts mended. */
    static Map<String, Object> settings(String id, int resolution, boolean fresh) {
        Map<String, Object> r = new LinkedHashMap<String, Object>(); r.put("use_asynchronous_gpu_emulation", true); r.put("gpu_accuracy", resolution < 3 ? 0 : 1); r.put("use_asynchronous_shaders", false); // 1 is Eden's "balanced"; its default for Android trades more glitches for speed
        r.put("airplane_mode", true);        // there is no Switch network here to wait for; Eden made this its default for Android after 0.2.1, because many games did not start without it
        if (in(id, "0100A3D008C5C000", "01008F6008C5E000")) { r.put("use_asynchronous_shaders", true); r.put("gpu_accuracy", 0); r.put("dma_accuracy", 0); r.put("fast_cpu_time", 1); r.put("fast_gpu_time", 0); }        // Pokémon Scarlet, Violet
        else if (in(id, "0100606026F12000")) { r.put("gpu_accuracy", 2); r.put("dma_accuracy", 2); r.put("fast_cpu_time", 1); r.put("use_vsync", 1); r.put("sync_memory_operations", true); r.put("use_reactive_flushing", true); r.put("enable_buffer_history", true); r.put("use_asynchronous_shaders", true); }        // FINAL FANTASY RESONANCE
        else if (in(id, "01002C9022770000", "01007A2027548000", "0100BAC01E57E000")) { r.put("use_asynchronous_shaders", true); r.put("dyna_state", 0); r.put("gpu_accuracy", 0); }        // Trails in the Sky 1st, 2nd; Ys X
        else if (in(id, "0100F7E00C70E000")) { r.put("gpu_accuracy", 2); r.put("use_reactive_flushing", true); }        // Hogwarts Legacy
        else if (in(id, "0100BC0018138000")) r.put("gpu_accuracy", 2);        // Super Mario RPG
        else if (in(id, "0100F43008C44000")) { if (fresh) r.put("use_asynchronous_shaders", true); }        // Pokémon Legends: Z-A: plays on while an effect is being built, which may show a moment later. The older engine could leave such an effect broken until the next start
        else if (in(id, "0100000000010000")) { if (!fresh) r.put("use_asynchronous_gpu_emulation", false); r.put("gpu_accuracy", 1); }        // Super Mario Odyssey stayed black for a player. Each engine gets its own default for Android; in the older one it was changed there for stability (5575d77520)
        return r; }
    /** The picture's level a game starts with. Hokkaido's authors play Switch 2 games at half size, also on phones far stronger than this app needs. */
    static int start(String id, int level) { return id.startsWith("04") ? 1 : level; }
    /** For a game that shows nothing: careful instead of fast, over every other setting and what was chosen by hand. The driver's own store of shaders is left aside too, in case it is the broken part. */
    static Map<String, Object> compatible() { Map<String, Object> r = new LinkedHashMap<String, Object>(); r.put("use_asynchronous_gpu_emulation", false); r.put("gpu_accuracy", 2); r.put("use_asynchronous_shaders", false); r.put("airplane_mode", true); r.put("use_vulkan_driver_pipeline_cache", false); r.put("nvdec_emulation", 1); r.put("resolution_setup", 3); r.put("rescale_hack", false); return r; }
    /** The engine gives a program id as a decimal number; everyone writes it as 16 hex digits. */
    static String hex(String id) { try { return String.format("%016X", Long.parseLong(id)); } catch (RuntimeException e) { return id == null ? "" : id.toUpperCase(Locale.ROOT); } }
    /** Games whose tiled drawing is known to hang the Adreno 650 (found and measured by eden-duo): the GPU draws them straight to memory. */
    static boolean steady(String id) { return in(id, "0100606026F12000"); }
    /** The engine writes this when the GPU stopped answering; the picture then stays frozen for good. */
    static boolean lost(String log) { return log != null && log.contains("Device loss occurred"); }
    /** The game itself gave up. The engine writes this and runs on with nothing in it: a black screen for good. */
    static boolean quit(String log) { return log != null && log.contains("Emulated program broke execution!"); }
    /** The console's own number for why, like 2162-0001. */
    static String code(String log) { java.util.regex.Matcher m = java.util.regex.Pattern.compile("SetTerminateResult: .*\\((\\d{4}-\\d{4})\\)").matcher(log); return m.find() ? m.group(1) : ""; }

    // ---- what a game's measured speed says about its picture. Step 0 is the level's own size, 1 and 2 are smaller ----
    static final int HEAVY = 0, PLAYABLE = 1, COMFORTABLE = 2, LIGHT = 2;
    static int size(int level, int step) { return Math.max(1, level - step); }
    /** switch-games.tsv: title id, target fps, C/J/E (E: heavy, starts one step lower), name. Gives target and first step by id. */
    static Map<String, int[]> games(String tsv) { Map<String, int[]> m = new HashMap<String, int[]>(); if (tsv != null) for (String l : tsv.split("\n")) { String[] f = l.split("\t"); if (f.length == 4) m.put(f[0].toUpperCase(Locale.ROOT), new int[] {Integer.parseInt(f[1]), f[2].equals("E") ? 1 : 0}); } return m; }
    /** One session's speeds, one every five seconds. */
    static final class Meter {
        private float[] v = new float[256]; private int n;
        void add(float f) { if (f < 1 || f > 200) return; if (n == v.length) v = Arrays.copyOf(v, n * 2); v[n++] = f; }       // loading, or a hiccup of the counter
        boolean enough() { return n >= 24; }
        /** p of the samples were slower than this. */
        float at(double p) { if (n == 0) return 0; float[] s = Arrays.copyOf(v, n); Arrays.sort(s); return s[(int) Math.round(p * (n - 1))]; } }
    /** What the game aims for: the list's word, or 60 once it has clearly run above 30. */
    static int target(int listed, float fastest) { return listed > 0 ? listed : fastest > 34 ? 60 : 30; }
    static int verdict(int target, float typical, float low) { return typical >= target * .93f && low >= target * .75f ? COMFORTABLE : typical >= target * .75f ? PLAYABLE : HEAVY; }
    /** The step for the next start, and 1 when the search is over. seen: typical speed by step, 0 when not measured. */
    static int[] next(int step, int verdict, float[] seen) {
        if (verdict == COMFORTABLE) return new int[] {step, 0};
        if (step > 0 && seen[step - 1] > 0 && seen[step] < seen[step - 1] * 1.07f) return new int[] {step - 1, 1};        // smaller but not faster: the processor is the limit, so take the sharper one back
        return step < LIGHT ? new int[] {step + 1, 0} : new int[] {step, 1}; }
    /** What is known about one game: the step it starts with, whether the search is over, and by step its usual speed and that of its slow moments, 0 when not measured. */
    static final class Known {
        int step; boolean settled, first = true; float top; final float[] usual = new float[3], slow = new float[3];
        /** The same after one more session. In the first one the shaders being built make the slow moments, so these count from the second on. */
        Known after(Meter m, int listed) {
            Known k = new Known(); k.first = false; k.step = step; k.settled = settled; k.top = Math.max(top, m.at(.9)); for (int i = 0; i < 3; i++) { k.usual[i] = usual[i]; k.slow[i] = slow[i]; }
            float u = k.usual[step] = m.at(.5), s = first ? 0 : m.at(.1); k.slow[step] = s; if (settled) return k;
            float[] seen = k.usual.clone(); if (step > 0 && slow[step - 1] > 0 && s > slow[step - 1] * 1.15f) seen[step - 1] = 0;        // the usual speed stops at the game's own limit; the slow moments show that smaller did help
            int[] r = next(step, verdict(target(listed, k.top), u, first ? u : s), seen); k.step = r[0]; k.settled = r[1] == 1;
            if (k.step > 0 && k.step < step && usual[k.step - 1] == 0) { k.step--; k.settled = false; }        // the size makes no difference, and the sharp one never had its try
            return k; } }
    private SwitchRecipe() {}
}
