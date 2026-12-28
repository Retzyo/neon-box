package com.retsyo.neonbox;

/** What one player is holding, from the touch screen and a controller together. No Android classes, so tests can run it. */
final class PadState {
    private int down; float lx, ly, rx, ry; private float lt, rt; private boolean analog;
    void button(int id, boolean d) { if (d && ((id == Pads.L2 && lt < 0.05f) || (id == Pads.R2 && rt < 0.05f))) analog = false; if (d) down |= 1 << id; else down &= ~(1 << id); }
    void axis(int stick, float x, float y) { if (stick == 0) { lx = x; ly = y; } else if (stick == 1) { rx = x; ry = y; } else { lt = x; rt = y; if (x > 0.05f || y > 0.05f) analog = true; } }
    boolean on(int id) { return (down >> id & 1) != 0; }
    /** 0..1. A trigger with travel gives its position; a plain button gives all or nothing. */
    float l2() { return analog ? lt : on(Pads.L2) ? 1 : 0; }
    float r2() { return analog ? rt : on(Pads.R2) ? 1 : 0; }
    static int byteOf(float v) { return Math.max(0, Math.min(255, Math.round(128 + v * 127.5f))); }
    static int shortOf(float v) { return Math.max(-32768, Math.min(32767, Math.round(v * 32767))); }

    // PlayStation 3 button words
    int ps3a() { return (on(Pads.SELECT) ? 1 : 0) | (on(Pads.L3) ? 2 : 0) | (on(Pads.R3) ? 4 : 0) | (on(Pads.START) ? 8 : 0) | (on(Pads.UP) ? 0x10 : 0) | (on(Pads.RIGHT) ? 0x20 : 0) | (on(Pads.DOWN) ? 0x40 : 0) | (on(Pads.LEFT) ? 0x80 : 0); }
    int ps3b() { return (l2() > 0.02f ? 1 : 0) | (r2() > 0.02f ? 2 : 0) | (on(Pads.L) ? 4 : 0) | (on(Pads.R) ? 8 : 0) | (on(Pads.X) ? 0x10 : 0) | (on(Pads.A) ? 0x20 : 0) | (on(Pads.B) ? 0x40 : 0) | (on(Pads.Y) ? 0x80 : 0); }
    private int p(int id) { return on(id) ? 255 : 0; }
    int[] ps3pressure() { return new int[] {p(Pads.RIGHT), p(Pads.LEFT), p(Pads.UP), p(Pads.DOWN), p(Pads.X), p(Pads.A), p(Pads.B), p(Pads.Y), p(Pads.L), p(Pads.R), Math.round(l2() * 255), Math.round(r2() * 255)}; }

    // Original Xbox: a word for the digital buttons, eight pressure bytes (A B X Y black white left right)
    int xbox() { return (on(Pads.UP) ? 1 : 0) | (on(Pads.DOWN) ? 2 : 0) | (on(Pads.LEFT) ? 4 : 0) | (on(Pads.RIGHT) ? 8 : 0) | (on(Pads.START) ? 0x10 : 0) | (on(Pads.SELECT) ? 0x20 : 0) | (on(Pads.L3) ? 0x40 : 0) | (on(Pads.R3) ? 0x80 : 0); }
    long xboxAnalog() { int[] v = {p(Pads.B), p(Pads.A), p(Pads.Y), p(Pads.X), p(Pads.R), p(Pads.L), Math.round(l2() * 255), Math.round(r2() * 255)}; long r = 0; for (int i = 0; i < 8; i++) r |= (long) v[i] << (8 * i); return r; }
}
