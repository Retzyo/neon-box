package org.yuzu.yuzu_emu.overlay.model;

/** Filled in or read by the Switch engine; the names are fixed by its library. */
public final class OverlayControlData {
    public boolean enabled;
    public kotlin.Pair foldablePosition;
    public java.lang.String id;
    public float individualScale;
    public kotlin.Pair landscapePosition;
    public kotlin.Pair portraitPosition;
    public int pressMode;        // only the newer engine (Lemon) knows it, and it makes these with one value more
    public OverlayControlData(java.lang.String a0, boolean a1, kotlin.Pair a2, kotlin.Pair a3, kotlin.Pair a4, float a5) { id = a0; enabled = a1; landscapePosition = a2; portraitPosition = a3; foldablePosition = a4; individualScale = a5; }
    public OverlayControlData(java.lang.String a0, boolean a1, kotlin.Pair a2, kotlin.Pair a3, kotlin.Pair a4, float a5, int a6) { this(a0, a1, a2, a3, a4, a5); pressMode = a6; }
}
