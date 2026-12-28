package dev.dfd.fractal.nativeinterface;

/** Fractal can read through Android's document links. Neon Box always gives it plain paths, so these only answer "no". */
public final class NativeFiles {
    public static int openContentUri(String uri) { return -1; }
    public static String[] listFiles(String uri) { return new String[0]; }
    public static boolean isDirectory(String uri) { return false; }
    public static boolean isFile(String uri) { return false; }
    public static boolean exists(String uri) { return false; }
}
