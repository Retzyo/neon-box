package org.yuzu.yuzu_emu.model;

/** Filled in or read by the Switch engine; the names are fixed by its library. */
public final class GameDir {
    public boolean deepScan;
    public java.lang.String uriString;
    public GameDir(java.lang.String a0, boolean a1) { uriString = a0; deepScan = a1; }
}
