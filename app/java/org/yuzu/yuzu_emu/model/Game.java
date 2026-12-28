package org.yuzu.yuzu_emu.model;

/** Filled in or read by the Switch engine; the names are fixed by its library. */
public final class Game {
    public java.lang.String developer;
    public boolean isHomebrew;
    public java.lang.String path;
    public java.lang.String programId;
    public java.lang.String title;
    public java.lang.String version;
    public Game(java.lang.String a0, java.lang.String a1, java.lang.String a2, java.lang.String a3, java.lang.String a4, boolean a5) { title = a0; path = a1; programId = a2; developer = a3; version = a4; isHomebrew = a5; }
}
