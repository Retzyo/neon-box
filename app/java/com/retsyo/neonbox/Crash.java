package com.retsyo.neonbox;

import android.app.*;
import android.content.Context;
import org.json.*;
import java.util.*;

/** Reads the note a game leaves while running. If the note is still there and the game is gone, the game crashed. */
final class Crash {
    static boolean gameAlive(Context c) { return gamePid(c) > 0; }
    static int gamePid(Context c) { List<ActivityManager.RunningAppProcessInfo> l = ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getRunningAppProcesses(); if (l != null) for (ActivityManager.RunningAppProcessInfo p : l) if (p.processName.endsWith(":game")) return p.pid; return 0; }
    static String tuneKey(Store s, String driver, String core, String game) { return Util.key(Device.info(s).optString("gpu") + "|" + driver) + "." + core + "." + game; }

    /** Returns what happened, after learning from it, or null. */
    static JSONObject check(Store s) {
        JSONObject n = s.load("running"); if (!n.has("core") || gameAlive(s.ctx)) return null; s.delete("running"); if ("paused".equals(n.optString("phase"))) return null;
        String why = "crash"; try { List<ApplicationExitInfo> l = ((ActivityManager) s.ctx.getSystemService(Context.ACTIVITY_SERVICE)).getHistoricalProcessExitReasons(null, 0, 8); for (ApplicationExitInfo i : l) if (i.getProcessName().endsWith(":game")) { if (i.getTimestamp() < n.optLong("t")) break; int r = i.getReason(); if (r == ApplicationExitInfo.REASON_USER_REQUESTED || r == ApplicationExitInfo.REASON_USER_STOPPED || r == ApplicationExitInfo.REASON_EXIT_SELF || r == ApplicationExitInfo.REASON_PACKAGE_UPDATED) return null; if (r == ApplicationExitInfo.REASON_LOW_MEMORY || (r == ApplicationExitInfo.REASON_SIGNALED && i.getStatus() == 9)) why = "memory"; else if (r == ApplicationExitInfo.REASON_ANR) why = "frozen"; break; } } catch (Exception e) { }
        learn(s, n); try { n.put("why", why); } catch (JSONException e) { } return n; }
    /** Only blames the quality level when it had just been raised; otherwise the driver is the likelier cause. */
    static void learn(Store s, JSONObject n) { if (!n.optBoolean("trial")) return; try (Util.Hold h = s.hold()) { JSONObject t = s.load("tune"); String k = tuneKey(s, n.optString("driver"), n.optString("core"), n.optString("game")); JSONObject o = t.optJSONObject(k); if (o == null) o = new JSONObject(); try { int lv = n.optInt("level"); o.put("failed", Math.min(lv, o.optInt("failed", 5))).put("level", Math.max(0, lv - 1)); t.put(k, o); } catch (JSONException e) { } s.save("tune", t); } }
    private Crash() {}
}
