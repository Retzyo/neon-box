package com.armsx3.core;

/** Progress reports from the PlayStation 3 engine: firmware, packages and first-run compiling. */
public class ProgressRepository {
    public interface Out { void progress(long id, long value, long max, String message); }
    public static volatile Out out;
    public static boolean onProgressEvent(long id, long value, long max, String message) { Out o = out; if (o != null) o.progress(id, value, max, message); return true; }
}
