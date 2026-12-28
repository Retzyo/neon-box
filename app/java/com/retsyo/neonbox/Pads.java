package com.retsyo.neonbox;

import java.util.*;

/** Controller logic without Android classes: key codes are Android's, results are libretro button ids. */
final class Pads {
    // libretro ids
    static final int B = 0, Y = 1, SELECT = 2, START = 3, UP = 4, DOWN = 5, LEFT = 6, RIGHT = 7, A = 8, X = 9, L = 10, R = 11, L2 = 12, R2 = 13, L3 = 14, R3 = 15, MENU = 100;
    static final String[] NAMES = {"B", "Y", "Select", "Start", "Up", "Down", "Left", "Right", "A", "X", "L", "R", "L2", "R2", "L3", "R3"};

    /** By position, not by letter: the bottom face button is always the bottom face button of the original console. */
    static Map<Integer, Integer> defaults() { Map<Integer, Integer> m = new LinkedHashMap<Integer, Integer>(); m.put(96, B); m.put(97, A); m.put(99, Y); m.put(100, X); m.put(102, L); m.put(103, R); m.put(104, L2); m.put(105, R2); m.put(106, L3); m.put(107, R3); m.put(108, START); m.put(109, SELECT); m.put(19, UP); m.put(20, DOWN); m.put(21, LEFT); m.put(22, RIGHT); m.put(110, MENU); return m; }

    /** Applies "keycode:button" pairs saved by the remap screen, then the Nintendo-style A/B, X/Y swap. */
    static Map<Integer, Integer> mapping(String saved, boolean swap) { Map<Integer, Integer> m = defaults(); if (saved != null) for (String p : saved.split(",")) { String[] a = p.split(":"); if (a.length == 2) try { int k = Integer.parseInt(a[0].trim()), v = Integer.parseInt(a[1].trim()); m.put(k, v); } catch (NumberFormatException e) { } }
        if (swap) for (Map.Entry<Integer, Integer> e : m.entrySet()) { int v = e.getValue(); e.setValue(v == A ? B : v == B ? A : v == X ? Y : v == Y ? X : v); } return m; }

    // Android axis ids
    static final int AX = 0, AY = 1, AZ = 11, ARX = 12, ARY = 13, ARZ = 14, HX = 15, HY = 16, LT = 17, RT = 18, GAS = 22, BRAKE = 23;
    /** Works out which axes are the right stick and the triggers; makers disagree. Returns {rx, ry, lt, rt}, -1 when absent. */
    static int[] axes(Set<Integer> have) {
        boolean trig = have.contains(LT) && have.contains(RT), pedals = have.contains(BRAKE) && have.contains(GAS); int lt = trig ? LT : pedals ? BRAKE : -1, rt = trig ? RT : pedals ? GAS : -1, rx = -1, ry = -1;
        boolean z = have.contains(AZ) && have.contains(ARZ), r = have.contains(ARX) && have.contains(ARY);
        if (z && r && lt < 0) { rx = ARX; ry = ARY; lt = AZ; rt = ARZ; }        // XInput-style pads without a layout file: Z and RZ are the triggers
        else if (z) { rx = AZ; ry = ARZ; } else if (r) { rx = ARX; ry = ARY; }
        return new int[] {rx, ry, lt, rt};
    }
    /** Round dead zone that keeps the full range beyond it. */
    static float[] stick(float x, float y, float dead) { double m = Math.sqrt(x * x + y * y); if (m <= dead || dead >= 1) return new float[] {0, 0}; double k = Math.min(1, (m - dead) / (0.97 - dead)) / m; return new float[] {(float) Math.max(-1, Math.min(1, x * k)), (float) Math.max(-1, Math.min(1, y * k))}; }

    /** Seats: the first four controllers get players 1-4; a controller keeps its seat while the app runs. */
    static final class Seats { final String[] seat = new String[4]; int of(String id) { for (int i = 0; i < 4; i++) if (id.equals(seat[i])) return i; for (int i = 0; i < 4; i++) if (seat[i] == null) { seat[i] = id; return i; } return -1; } void leave(String id) { for (int i = 0; i < 4; i++) if (id.equals(seat[i])) seat[i] = null; } boolean any() { for (String s : seat) if (s != null) return true; return false; } }

    static String brand(String name, int vendor) { String n = name == null ? "" : name.toLowerCase(Locale.ROOT); if (n.contains("gamesir") || vendor == 0x3537) return "GameSir"; if (vendor == 0x054c || n.contains("dualsense") || n.contains("dualshock")) return "PlayStation"; if (vendor == 0x045e || n.contains("xbox")) return "Xbox"; if (vendor == 0x057e || n.contains("joy-con") || n.contains("pro controller")) return "Nintendo"; if (vendor == 0x2dc8 || n.contains("8bitdo")) return "8BitDo"; if (n.contains("backbone") || vendor == 0x358a) return "Backbone"; if (n.contains("razer") || vendor == 0x1532) return "Razer"; if (n.contains("gamevice")) return "Gamevice"; if (n.contains("ipega")) return "ipega"; return ""; }
    private Pads() {}
}
