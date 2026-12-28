package com.retsyo.neonbox;

import java.util.*;

/**
 * Finds the picture quality this phone can keep up for a whole session, by measuring the real game on the real phone.
 *
 * Four inputs: speed (fps, slow frames), heat (Android's thermal status and its forecast), load (where the engine reports it)
 * and what earlier sessions learnt for this exact phone, driver, engine and game. An input an engine cannot give is passed as
 * -1 or NaN and is then left out, never guessed.
 *
 * The approach follows ideas from nvdriver-tune (MIT, github.com/nvdriver/nvdriver): begin with safe values, tie what was
 * learned to the exact hardware, write down what is being tried before trying it, and never go back to a step that failed.
 * No code was copied. Levels go from 0 (light) to 4 (maximum).
 */
final class AutoTune {
    static final int MIN = 0, MAX = 4, WARMUP = 20, TRIAL = 30, REST = 60, REST_MAX = 300, REST_LONG = 900;
    /** Forecast of the thermal headroom: 1.0 is where Android starts to slow the phone down. The gap between the two is the hysteresis. */
    static final double HOT = 0.95, COOL = 0.85;
    int level, ceiling, sustain = MAX, trialLeft = 0, thermal = 0; boolean locked, live = true, tryNext = false; double headroom = Double.NaN;
    private int warm = WARMUP, calm = 0, sinceChange = 0, heatDrop = 0, heatEvents = 0, hotFor = 0, coolFor = 0, sinceHeat = 1 << 20, rest = REST; private boolean hold;
    private final ArrayDeque<Boolean> bad = new ArrayDeque<Boolean>();

    /** @param failed lowest level known to crash or run slowly here, or MAX+1 when none is known. */
    AutoTune(int start, int failed, boolean locked) { this.ceiling = clamp(failed - 1, MIN, MAX); this.level = clamp(start, MIN, ceiling); this.locked = locked; }
    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    /** Android thermal status: 0 none .. 3 severe .. 6 shutdown. */
    void setThermal(int t) { thermal = t; }

    int tick(double fps, double target, double busy) { return tick(fps, target, busy, -1); }
    /** Feed once per second. Returns the level to use now. target <= 0: the engine has no known full speed, so only heat counts. */
    int tick(double fps, double target, double busy, double slowFrames) {
        if (locked) return level;
        heat();
        if (warm > 0) { warm--; return effective(); }
        if (target <= 0) return effective();
        sinceChange++; if (trialLeft > 0) trialLeft--;
        if (hold) return effective();                                  // this engine changes quality only at the next start
        bad.addLast(fps < target * 0.93 || busy > 96 || slowFrames > 12); if (bad.size() > 10) bad.removeFirst();
        int n = 0; for (boolean b : bad) if (b) n++;
        if (n >= 6 && effective() > MIN) {
            if (thermal >= 2 || headroom >= HOT) { if (live) coolDown(); }   // slowed down by heat: that says nothing about the level itself
            else if (heatDrop == 0) { ceiling = level - 1; change(level - 1); trialLeft = 0; }
            return effective();
        }
        boolean easy = fps >= target * 0.985 && busy < 55 && slowFrames <= 3 && thermal <= 1 && !(headroom > COOL) && heatDrop == 0;
        calm = easy ? calm + 1 : 0;
        int wait = level + 1 > sustain ? REST_MAX : busy < 0 ? 90 : 45; // less is known, or it got hot there before: wait longer
        if (calm >= wait && level < ceiling && sinceChange > 45) { if (level + 1 > sustain) sustain = MAX; change(level + 1); if (live) trialLeft = TRIAL; else tryNext = true; }
        return effective();
    }
    private void change(int to) { level = to; bad.clear(); calm = 0; sinceChange = 0; warm = 6; hold = !live; }

    /** Goes down fast, comes back slowly, and waits longer each time it got hot again. A level that got hot twice is left alone for a quarter of an hour. */
    private void heat() {
        boolean severe = thermal >= 3, hot = severe || headroom >= HOT, cool = thermal <= 1 && !(headroom > COOL);
        hotFor = hot ? hotFor + 1 : 0; coolFor = cool ? coolFor + 1 : 0; sinceHeat++;
        if (!live) { if (hotFor == 60) sustain = Math.min(sustain, Math.max(MIN, level - 1)); return; }
        if (hotFor >= (severe ? 1 : 10)) coolDown();
        else if (heatDrop > 0) { int w = effective() + 1 > sustain ? REST_LONG : rest; if (coolFor < w || sinceHeat < w) return; if (w == REST_LONG) sustain = MAX; heatDrop--; sinceHeat = 0; coolFor = 0; calm = 0; bad.clear(); warm = 6; }
    }
    private void coolDown() {
        if (effective() == MIN || heatDrop == 2 || (heatEvents > 0 && sinceHeat < (thermal >= 3 ? 20 : 45))) return;
        heatDrop++; heatEvents++; sinceHeat = 0; coolFor = 0; calm = 0; bad.clear(); warm = 6; rest = Math.min(REST_MAX, REST << Math.min(3, heatEvents - 1));
        if (heatEvents > 1) sustain = Math.min(sustain, effective());
    }
    int effective() { return Math.max(MIN, level - heatDrop); }
    boolean onTrial() { return trialLeft > 0; }

    /** Starting level for a phone class: one below what it should manage, so the first minutes are smooth and it climbs from there. */
    static int startLevel(int tier) { return clamp(tier - 1, MIN, MAX); }
}
