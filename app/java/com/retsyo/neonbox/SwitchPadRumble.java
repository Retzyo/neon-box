package com.retsyo.neonbox;

import org.yuzu.yuzu_emu.features.input.*;

/** One side of one player's rumble. The engine mixes both sides of its own player into one number, so every side is given a device of its own to shake. */
final class SwitchPadRumble implements YuzuInputDevice {
    static final String ID = "00000000000000000000000000000000"; private static final int LEFT = 14, RIGHT = 0;        // the buttons whose device shakes: d-pad right, A
    private final Engine to; private final int player, side; private final int[] both;
    private SwitchPadRumble(Engine e, int p, int s, int[] b) { to = e; player = p; side = s; both = b; }
    /** The mapping only names where to shake; buttons and sticks still come from the overlay events. */
    static int[][] attach(Engine e) { int[][] now = new int[4][2]; for (int p = 0; p < 4; p++) for (int s = 0; s < 2; s++) { SwitchPadRumble d = new SwitchPadRumble(e, p, s, now[p]); NativeInput.registerController(d); NativeInput.setButtonParamImpl(p, s == 0 ? LEFT : RIGHT, "engine:android,guid:" + ID + ",port:" + d.getPort()); } return now; }
    static void quiet(Engine e, int[][] now) { if (now != null) for (int p = 0; p < now.length; p++) synchronized (now[p]) { if (now[p][0] + now[p][1] > 0) { now[p][0] = now[p][1] = 0; e.send("rumble", p + ",0,0"); } } }
    @Override public void vibrate(float f) { int v = f > 0 ? Math.max(1, Math.min(255, Math.round(f * 255))) : 0; synchronized (both) { if (both[side] == v) return; both[side] = v; to.send("rumble", player + "," + (both[0] << 8) + "," + (both[1] << 8)); } }
    @Override public String getName() { return "Neon Box"; }
    @Override public String getGUID() { return ID; }
    @Override public int getPort() { return 200 + player * 2 + side; }
    @Override public boolean getSupportsVibration() { return true; }
    @Override public Integer[] getAxes() { return new Integer[0]; }
    @Override public boolean[] hasKeys(int[] keys) { return new boolean[keys.length]; }
}
