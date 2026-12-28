package org.yuzu.yuzu_emu.features.input.model;

/** Filled in or read by the Switch engine; the names are fixed by its library. */
public final class PlayerInput {
    public java.lang.String[] analogs;
    public long bodyColorLeft;
    public long bodyColorRight;
    public long buttonColorLeft;
    public long buttonColorRight;
    public java.lang.String[] buttons;
    public boolean connected;
    public java.lang.String[] motions;
    public java.lang.String profileName;
    public boolean useSystemVibrator;
    public boolean vibrationEnabled;
    public int vibrationStrength;
    public PlayerInput(boolean a0, java.lang.String[] a1, java.lang.String[] a2, java.lang.String[] a3, boolean a4, int a5, long a6, long a7, long a8, long a9, java.lang.String a10, boolean a11) { connected = a0; buttons = a1; analogs = a2; motions = a3; vibrationEnabled = a4; vibrationStrength = a5; bodyColorLeft = a6; bodyColorRight = a7; buttonColorLeft = a8; buttonColorRight = a9; profileName = a10; useSystemVibrator = a11; }
}
