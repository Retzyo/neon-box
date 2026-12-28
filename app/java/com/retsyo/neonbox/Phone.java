package com.retsyo.neonbox;

import java.util.Locale;
import java.util.regex.*;

/** Turns a GPU name and memory size into a class from 0 (basic) to 4 (flagship). It is only a first guess; AutoTune measures the truth. */
final class Phone {
    static int tier(String gpu, long ramMb, int maxCpuMhz) {
        String g = gpu == null ? "" : gpu.toLowerCase(Locale.ROOT); int t = -1; Matcher m;
        if ((m = Pattern.compile("adreno[^0-9]*(\\d{3})").matcher(g)).find()) { int n = Integer.parseInt(m.group(1)); if (n < 540) t = 0; else if (n < 618) t = 1; else if (n < 640) t = 2; else if (n < 660) t = 3; else if (n < 700) t = 3; else if (n < 725) t = 2; else if (n < 740) t = 3; else if (n < 800) t = 4; else if (n < 830) t = 3; else t = 4; if (n >= 610 && n < 618) t = 1; if (n == 540) t = 1; }
        else if (g.contains("immortalis")) t = 4;
        else if ((m = Pattern.compile("mali-g(\\d{2,3})(?:[^0-9]*mc?(\\d+))?").matcher(g)).find()) { int n = Integer.parseInt(m.group(1)); int c = m.group(2) == null ? 0 : Integer.parseInt(m.group(2)); if (n < 60) t = n == 57 && c >= 4 ? 1 : 0; else if (n < 76) t = 1; else if (n < 100) t = 2; else if (n < 700) t = n >= 610 && c >= 4 ? 2 : 1; else t = c > 0 && c < 6 ? 2 : 3; }
        else if (g.contains("mali-t")) t = 0;
        else if ((m = Pattern.compile("xclipse[^0-9]*(\\d{3})").matcher(g)).find()) { int n = Integer.parseInt(m.group(1)); t = n >= 940 ? 4 : n >= 900 ? 3 : 2; }
        else if (g.contains("powervr") || g.contains("rogue") || g.contains("img ")) t = g.contains("dxt") ? 3 : 1;
        else if (g.contains("maleoon")) t = 3;
        if (t < 0) t = maxCpuMhz > 2900 ? 3 : maxCpuMhz > 2300 ? 2 : 1;
        if (ramMb > 0 && ramMb < 3500) t = Math.min(t, 1); else if (ramMb > 0 && ramMb < 5200) t = Math.min(t, 2);
        return t;
    }
    /** Custom Turnip drivers exist only for Qualcomm Adreno 6xx and newer. */
    static boolean turnip(String gpu) { Matcher m = Pattern.compile("(?i)adreno[^0-9]*(\\d{3})").matcher(gpu == null ? "" : gpu); return m.find() && Integer.parseInt(m.group(1)) >= 600; }
    static int adreno(String gpu) { Matcher m = Pattern.compile("(?i)adreno[^0-9]*(\\d{3})").matcher(gpu == null ? "" : gpu); return m.find() ? Integer.parseInt(m.group(1)) : 0; }
    private Phone() {}
}
