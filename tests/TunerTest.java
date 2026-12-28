package com.retsyo.neonbox;
import java.util.*;
/** Speed, heat and memory of the Switch engine: what is learned about a game, and the settings it gets. Compiled and run like LogicTest. */
public class TunerTest {
  static int ok = 0, bad = 0; static void eq(String n, Object a, Object b) { if (a == null ? b == null : a.equals(b)) ok++; else { bad++; System.out.println("FAIL " + n + ": " + a + " instead of " + b); } }

  /** A game on a phone: by step its speed most of the time and in its slow moments, and how many of 20 moments are slow. */
  static final class Game { int listed, start, slow = 4, menus; boolean builds; final float[][] v; Game(int listed, float... v) { this.listed = listed; this.v = new float[][] {{v[0], v[1]}, {v[2], v[3]}, {v[4], v[5]}}; }
    SwitchRecipe.Meter play(int step, boolean firstTime) { SwitchRecipe.Meter m = new SwitchRecipe.Meter(); for (int i = 0; i < 120; i++) { int q = i % 20; float f = q < slow ? v[step][1] : v[step][0]; if (q >= 20 - menus) f = 60; else if (firstTime && builds && q > 7 && q < 12) f = 12; m.add(f); } return m; } }
  /** The steps of nine sessions, and "*" once the search is over. */
  static String steps(Game g) { SwitchRecipe.Known k = new SwitchRecipe.Known(); k.step = g.start; StringBuilder b = new StringBuilder(); for (int i = 0; i < 9; i++) { b.append(k.step); if (k.settled) b.append('*'); k = k.after(g.play(k.step, i == 0), g.listed); } return b.toString(); }

  static void learns() {
    Game g = new Game(30, 30, 28, 30, 29, 30, 30); eq("a fast game stays sharp", steps(g), "000000000");
    g.builds = true; eq("shaders built in the first session say nothing about the size", steps(g), "000000000");
    g = new Game(30, 30, 17, 30, 24, 30, 28); eq("slow moments the GPU causes: smaller helps", steps(g), "001111111");
    g = new Game(30, 30, 13, 30, 18, 30, 25); eq("and one more step when one is not enough", steps(g), "001222222");
    g = new Game(60, 60, 30, 60, 40, 60, 52); eq("the same at 60", steps(g), "001222222");
    g = new Game(30, 30, 17, 30, 17, 30, 17); eq("slow moments the processor causes: sharp again, for good", steps(g), "0010*0*0*0*0*0*");
    g = new Game(30, 18, 14, 18, 14, 18, 14); eq("the processor is too slow: sharp again, for good", steps(g), "010*0*0*0*0*0*0*");
    g.start = 1; eq("also for a game that starts smaller", steps(g), "12010*0*0*0*0*");
    g = new Game(30, 12, 9, 18, 14, 18, 14); g.start = 1; eq("unless sharp is slower", steps(g), "120121*1*1*1*");
    g = new Game(30, 18, 14, 24, 19, 30, 26); eq("a slow GPU: the smallest", steps(g), "012222222");
    g = new Game(30, 12, 9, 16, 12, 20, 15); eq("too slow at any size: the smallest, for good", steps(g), "0122*2*2*2*2*2*");
    g = new Game(0, 30, 28, 30, 29, 30, 30); g.menus = 4; eq("30 with menus at 60, in no list: one try, then sharp", steps(g), "010*0*0*0*0*0*0*");
    g = new Game(0, 45, 38, 60, 50, 60, 58); eq("in no list, above 30: it aims for 60", steps(g), "011111111");
    // any game: the search ends, and never at a smaller picture that is no faster than a sharper one
    Random z = new Random(865); int restless = 0, blurred = 0; for (int i = 0; i < 20000; i++) { int cap = z.nextBoolean() ? 30 : 60; float a = 8 + z.nextFloat() * 70, gain = z.nextInt(3) == 0 ? 1 : 1 + z.nextFloat() * .6f, dip = .4f + z.nextFloat() * .6f; float[] v = new float[6]; for (int s = 0; s < 3; s++) { float f = (float) (a * Math.pow(gain, s)); v[s * 2] = Math.min(cap, f); v[s * 2 + 1] = Math.min(cap, f * dip); }
      Game r = new Game(z.nextInt(4) == 0 ? 0 : cap, v); r.start = z.nextInt(4) == 0 ? 1 : 0; r.slow = z.nextInt(6); r.builds = z.nextBoolean(); String s = steps(r).replace("*", ""); if (s.charAt(7) != s.charAt(8) || s.charAt(6) != s.charAt(8)) restless++; if (r.start == 0 && gain == 1 && s.charAt(8) != '0' && a * dip < cap * .7f && a < cap * .9f) blurred++; }
    eq("the search always ends", restless, 0); eq("never a smaller picture for nothing", blurred, 0); }

  /** Eden 3cdd2ce141 made it the default for Android after 0.2.1: with a network that is there but answers nothing, some games never start. */
  static void settings() { eq("no network for any game", SwitchRecipe.settings("0", 3, true).get("airplane_mode"), true); eq("nor for one with its own settings", SwitchRecipe.settings("0100F7E00C70E000", 3, true).get("airplane_mode"), true); eq("nothing touched that Eden left alone", SwitchRecipe.settings("0", 3, true).size(), 4); }

  public static void main(String[] a) throws Exception { learns(); settings(); System.out.println(ok + " passed, " + bad + " failed"); if (bad > 0) System.exit(1); } }
