package com.retsyo.neonbox;

import android.content.*;
import android.content.pm.*;
import org.json.*;
import java.io.*;

/** The big consoles run in their own open-source apps. This finds and opens them. */
final class Engines {
    static String installed(Context c, JSONObject sys) { JSONObject a = sys.optJSONObject("app"); if (a == null) return null; String any = null;
        // Some apps are rebuilt under other names, like the first Neon Box for Wii U, so look for the screen that runs games too.
        if (a.has("activity")) for (ResolveInfo r : c.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_VIEW).setDataAndType(android.net.Uri.parse("content://neonbox.files/x/game.wua"), "application/octet-stream"), PackageManager.MATCH_ALL)) if (r.activityInfo != null && a.optString("activity").equals(r.activityInfo.name)) { if (String.valueOf(r.activityInfo.applicationInfo.loadLabel(c.getPackageManager())).startsWith("Neon Box")) return r.activityInfo.packageName; any = r.activityInfo.packageName; }
        for (String p : Store.list(a.optJSONArray("pkgs"))) try { PackageInfo i = c.getPackageManager().getPackageInfo(p, 0); if (i.applicationInfo.enabled) return p; } catch (PackageManager.NameNotFoundException e) { } return any; }
    static String version(Context c, String pkg) { try { return c.getPackageManager().getPackageInfo(pkg, 0).versionName; } catch (Exception e) { return ""; } }
    static boolean launch(Context c, JSONObject sys, String path) { String p = installed(c, sys); if (p == null) return false; if (path != null) { android.net.Uri u = FileProvider.uri(c, new File(path)); for (String type : new String[] {"application/octet-stream", null}) { Intent i = new Intent(Intent.ACTION_VIEW).setPackage(p).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK); if (type == null) i.setData(u); else i.setDataAndType(u, type); try { c.startActivity(i); return true; } catch (ActivityNotFoundException e) { } } } Intent m = c.getPackageManager().getLaunchIntentForPackage(p); if (m == null) return false; c.startActivity(m); return true; }
    private Engines() {}
}
