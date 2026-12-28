package org.yuzu.yuzu_emu.features.input;

/** An input device as the Switch engine asks about it. */
public interface YuzuInputDevice { String getName(); String getGUID(); int getPort(); boolean getSupportsVibration(); void vibrate(float intensity); Integer[] getAxes(); boolean[] hasKeys(int[] keys); }
