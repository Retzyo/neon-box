package org.yuzu.yuzu_emu.utils;

public final class GameMetadata {
    /** Ask this first: for a file nobody can read, getProgramId crashes. */
    public static native boolean getIsValid(String path);
    public static native String getProgramId(String path);
    public static native String getTitle(String path);
    public static native String getDeveloper(String path);
    public static native String getVersion(String path, boolean reload);
    public static native byte[] getIcon(String path);
    public static native void resetMetadata();
}
