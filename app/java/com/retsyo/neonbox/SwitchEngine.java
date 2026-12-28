package com.retsyo.neonbox;

import java.io.File;

/** The Switch engine comes in three: the usual one (Lemon), the one Neon Box had before (Eden) for a game that ran better with it, and Hokkaido for games of the Switch 2. They answer to the same class names, so a process can only ever hold one of them. No Android classes. */
final class SwitchEngine {
    static final String NEW = "lemon-android", OLD = "yuzu-android", TWO = "hokkaido-android"; private static String loaded;
    /** Every Switch 2 game has an id that begins with 04. */
    static boolean two(long id) { return id >>> 56 == 4; }
    /** What was chosen: "1" the usual one, "0" the one before, "2" Hokkaido. Without a choice the game decides. */
    static String pick(String choice, long id) { return choice != null && !choice.isEmpty() ? choice : two(id) ? "2" : "1"; }
    /** The one that is wanted, then the others: a build may hold only some of them. */
    static String[] order(String c) { return c.equals("0") ? new String[] {OLD, NEW} : c.equals("2") ? new String[] {TWO, NEW, OLD} : new String[] {NEW, OLD}; }
    static synchronized String load(String choice) { if (loaded != null) return loaded; UnsatisfiedLinkError why = null; for (String n : order(choice)) try { System.loadLibrary(n); return loaded = n; } catch (UnsatisfiedLinkError e) { if (why == null) why = e; } throw why; }
    /** The file of the usual one, and so also whether there is one at all. */
    static File file(File dir) { File f = new File(dir, "lib" + NEW + ".so"); return f.exists() ? f : new File(dir, "lib" + OLD + ".so"); }
    private SwitchEngine() {}
}
