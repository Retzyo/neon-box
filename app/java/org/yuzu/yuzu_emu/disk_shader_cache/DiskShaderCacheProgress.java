package org.yuzu.yuzu_emu.disk_shader_cache;

/** Shader loading progress, reported by the Switch engine while a game starts. */
public final class DiskShaderCacheProgress {
    public interface Out { void progress(int stage, int done, int total); }
    public static volatile Out out;
    public enum LoadCallbackStage { Prepare, Build, Complete }
    public static void loadProgress(int stage, int done, int total) { Out o = out; if (o != null) o.progress(stage, done, total); }
}
