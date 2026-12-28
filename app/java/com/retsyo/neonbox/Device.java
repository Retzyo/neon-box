package com.retsyo.neonbox;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.opengl.*;
import android.os.*;
import org.json.*;
import java.io.File;

/** What this phone is, measured once and kept with the settings. */
final class Device {
    private static JSONObject now; private static long at;
    /** A GPU that does not say its name, as right after the phone starts, is asked again a minute later and not remembered as unknown. */
    static JSONObject info(Store s) {
        JSONObject o = s.load("device"); String fp = Build.FINGERPRINT + "|3"; if (fp.equals(o.optString("fp"))) return o; if (now != null && SystemClock.elapsedRealtime() - at < 60000) return now; o = new JSONObject();
        try { String gpu = gpu(); ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo(); ((ActivityManager) s.ctx.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(m); long ram = m.totalMem >> 20; int mhz = 0, cores = 0; for (int i = 0; i < 16; i++) { String t = Util.read(new File("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq")); if (t == null) continue; cores++; try { mhz = Math.max(mhz, Integer.parseInt(t.trim()) / 1000); } catch (NumberFormatException e) { } }
            o.put("fp", fp).put("model", Build.MANUFACTURER + " " + Build.MODEL).put("soc", (Build.SOC_MANUFACTURER + " " + Build.SOC_MODEL).trim()).put("android", Build.VERSION.RELEASE).put("sdk", Build.VERSION.SDK_INT).put("gpu", gpu).put("ram", ram).put("mhz", mhz).put("cpus", cores > 0 ? cores : Runtime.getRuntime().availableProcessors()).put("tier", Phone.tier(gpu, ram, mhz)).put("turnip", Phone.turnip(gpu)).put("v82", v82());
            PackageManager pm = s.ctx.getPackageManager(); o.put("vk11", pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION, 0x401000)); o.put("tv", pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)); if (!gpu.isEmpty()) s.save("device", o); else { now = o; at = SystemClock.elapsedRealtime(); } } catch (JSONException e) { }
        return o; }
    /** ARMv8.2 shows up as atomics plus half-precision in the CPU feature list. */
    static boolean v82() { String t = Util.read(new File("/proc/cpuinfo")); return t == null || (t.contains("atomics") && t.contains("asimdhp")); }
    private static String gpu() { EGLDisplay d = EGL14.eglGetDisplay(0); int[] v = new int[2]; if (!EGL14.eglInitialize(d, v, 0, v, 1)) return ""; EGLConfig[] c = new EGLConfig[1]; int[] n = new int[1]; EGL14.eglChooseConfig(d, new int[] {EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE}, 0, c, 0, 1, n, 0); if (n[0] < 1) return ""; EGLContext x = EGL14.eglCreateContext(d, c[0], EGL14.EGL_NO_CONTEXT, new int[] {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0); EGLSurface p = EGL14.eglCreatePbufferSurface(d, c[0], new int[] {EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE}, 0); EGL14.eglMakeCurrent(d, p, p, x); String r = GLES20.glGetString(GLES20.GL_RENDERER); EGL14.eglMakeCurrent(d, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); EGL14.eglDestroySurface(d, p); EGL14.eglDestroyContext(d, x); return r == null ? "" : r; }
    private Device() {}
}
