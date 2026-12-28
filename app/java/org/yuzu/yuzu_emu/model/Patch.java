package org.yuzu.yuzu_emu.model;

/** Filled in or read by the Switch engine; the names are fixed by its library. */
public final class Patch {
    public boolean enabled;
    public java.lang.String name;
    public java.lang.String programId;
    public java.lang.String titleId;
    public int type;
    public java.lang.String version;
    public Patch(boolean a0, java.lang.String a1, java.lang.String a2, int a3, java.lang.String a4, java.lang.String a5, long a6, int a7) { enabled = a0; name = a1; version = a2; type = a3; programId = a4; titleId = a5; }
}
