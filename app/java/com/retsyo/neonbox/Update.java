package com.retsyo.neonbox;

import android.app.PendingIntent;
import android.content.*;
import android.content.pm.*;
import android.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;

/** Newer versions of Neon Box itself, from the project's releases on GitHub. Looked for while the menu is open and the phone is online; the person has the last word before anything is installed. */
final class Update {
    static final String REPO = "Retzyo/neon-box", ACTION = "com.retsyo.neonbox.UPDATE"; private static final long EVERY = 3600000, AGAIN = 300000;
    private static final AtomicBoolean LOOKING = new AtomicBoolean(), GIVING = new AtomicBoolean(); private static long tried = -AGAIN; private static boolean triedPaid; static volatile int session;

    /** Whole numbers with dots only, so an alpha such as 1.7A never counts as newer. */
    static boolean newer(String a, String b) { if (!a.matches("\\d{1,9}(\\.\\d{1,9})*")) return false; String[] x = a.split("\\."), y = b.replaceAll("[^0-9.].*", "").split("\\."); for (int i = 0; i < Math.max(x.length, y.length); i++) { int p = i < x.length ? Integer.parseInt(x[i]) : 0, q = i < y.length && y[i].matches("\\d{1,9}") ? Integer.parseInt(y[i]) : 0; if (p != q) return p > q; } return false; }
    /** The newest finished release with an APK that can be checked. bad is the checksum of one that turned out not to be ours. */
    static JSONObject pick(JSONArray l, String have, String bad) throws JSONException { JSONObject r = null; for (int i = 0; i < l.length(); i++) { JSONObject o = l.getJSONObject(i); if (o.optBoolean("draft") || o.optBoolean("prerelease")) continue; String v = o.optString("tag_name").replaceFirst("^v", ""); if (!newer(v, r == null ? have : r.getString("v"))) continue; JSONArray f = o.optJSONArray("assets"); for (int k = 0; f != null && k < f.length(); k++) { JSONObject x = f.getJSONObject(k); String sha = x.optString("digest"), u = x.optString("browser_download_url"); if (x.optString("name").matches("NeonBox-.*\\.apk") && Net.checkable(sha) && Net.trusted(u) && !sha.equalsIgnoreCase(bad)) { r = new JSONObject().put("v", v).put("url", u).put("sha", sha).put("size", x.optLong("size")); break; } } } return r; }

    static File file(Context c, String v) { return new File(c.getFilesDir(), "update/NeonBox-" + v + ".apk"); }
    private static String mine(Context c) { try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (PackageManager.NameNotFoundException e) { return "0"; } }
    private static JSONObject found(Context c, Store s) { JSONObject o = s.load("update").optJSONObject("found"); return o != null && newer(o.optString("v"), mine(c)) ? o : null; }
    private static boolean ready(Context c, JSONObject o) { return o.optLong("size") > 0 && file(c, o.optString("v")).length() == o.optLong("size"); }       // the file gets this name only after its checksum was right
    /** For the page: the version that waits, or nothing. */
    static Object state(Context c, Store s) throws JSONException { JSONObject o = found(c, s); return o == null ? JSONObject.NULL : new JSONObject().put("v", o.optString("v")).put("mb", Math.max(1, Math.round(o.optLong("size") / 1048576.0))).put("ready", ready(c, o)); }
    /** Once an update is in, its file has done its work. */
    static void tidy(MainActivity a) { JSONObject o = found(a, a.store()); File[] l = new File(a.getFilesDir(), "update").listFiles(); if (l != null && !LOOKING.get()) for (File f : l) if (o == null || !f.equals(file(a, o.optString("v")))) f.delete(); }

    /** Runs while the menu is in front, and hears at once when the phone comes online. */
    static ConnectivityManager.NetworkCallback listen(final MainActivity a) { if (!a.published()) return null; ConnectivityManager.NetworkCallback c = new ConnectivityManager.NetworkCallback() { @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities k) { if (k.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) look(a, false); } }; try { a.getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(c); return c; } catch (RuntimeException e) { return null; } }
    static void deaf(MainActivity a, ConnectivityManager.NetworkCallback c) { if (c != null) try { a.getSystemService(ConnectivityManager.class).unregisterNetworkCallback(c); } catch (RuntimeException e) { } }

    /** asked: the person pressed the button and wants an answer either way. */
    static void look(final MainActivity a, final boolean asked) {
        if (!a.published()) return; final boolean paid = a.getSystemService(ConnectivityManager.class).isActiveNetworkMetered(); long now = android.os.SystemClock.elapsedRealtime();
        synchronized (LOOKING) { if (!asked && triedPaid == paid && now - tried < AGAIN) return; tried = now; triedPaid = paid; } final Store s = a.store(); final boolean self = s.settings().optBoolean("autoupdate", true); if (!asked && !self || !LOOKING.compareAndSet(false, true)) return;
        new Thread("update") { @Override public void run() { try { JSONObject o = s.load("update"); long t = System.currentTimeMillis(), at = o.optLong("checked");
                if (asked || t < at || t - at > EVERY) { JSONObject n = pick(Net.releases(REPO, 20), mine(a), o.optString("bad")); o.put("checked", t).put("found", n); s.save("update", o); }
                JSONObject n = found(a, s); if (n == null) { if (asked) a.send("toast", T.s("upd_none")); return; } if (!ready(a, n) && self && !paid) fetch(a, s, n); a.send("update", state(a, s)); }
            catch (Exception e) { android.util.Log.w("NeonBox", "update", e); if (asked) a.send("toast", T.why(e, "upd_fail")); } finally { LOOKING.set(false); } } }.start(); }
    /** The person said yes to the download, on mobile data too. */
    static void get(final MainActivity a) { if (!LOOKING.compareAndSet(false, true)) return; new Thread("update") { @Override public void run() { Store s = a.store(); try { JSONObject n = found(a, s); if (n != null && !ready(a, n)) fetch(a, s, n); a.send("update", state(a, s)); } catch (Exception e) { android.util.Log.w("NeonBox", "update", e); a.send("toast", T.why(e, "upd_fail")); } finally { LOOKING.set(false); } } }.start(); }
    private static void fetch(MainActivity a, Store s, JSONObject n) throws IOException, JSONException { if (!a.take("update")) return; try { File f = file(a, n.optString("v")); Net.download(n.optString("url"), f, n.optString("sha"), new Intake.Bar(a, "update")); PackageManager m = a.getPackageManager(); PackageInfo me; try { me = m.getPackageInfo(a.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES); } catch (PackageManager.NameNotFoundException e) { throw new IOException(e); }
            if (!ours(m.getPackageArchiveInfo(f.getPath(), PackageManager.GET_SIGNING_CERTIFICATES), me)) { f.delete(); JSONObject o = s.load("update"); o.put("bad", n.optString("sha")).remove("found"); s.save("update", o); throw new IOException("not our update"); } } finally { a.give("update"); } }
    /** The same app, a higher number and the same signature. Android would refuse anything else, but only after the person has said yes. */
    static boolean ours(PackageInfo n, PackageInfo me) { return n != null && n.signingInfo != null && me.signingInfo != null && me.packageName.equals(n.packageName) && n.getLongVersionCode() > me.getLongVersionCode() && keys(n).equals(keys(me)); }
    private static Set<Signature> keys(PackageInfo p) { Signature[] l = p.signingInfo.getApkContentsSigners(); return new HashSet<Signature>(l == null ? new ArrayList<Signature>() : Arrays.asList(l)); }

    /** Hands the file to Android, which asks the person, closes Neon Box and puts the new one in its place. */
    static void install(final MainActivity a) { if (Crash.gameAlive(a)) { a.send("toast", T.s("game_open")); return; } if (!GIVING.compareAndSet(false, true)) return; hear(a.getApplicationContext());
        new Thread("install") { @Override public void run() { int id = 0; PackageInstaller p = a.getPackageManager().getPackageInstaller(); try { JSONObject n = found(a, a.store()); if (n == null || !ready(a, n)) return; File f = file(a, n.optString("v")); PackageInstaller.SessionParams q = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL); q.setAppPackageName(a.getPackageName()); q.setSize(f.length()); id = p.createSession(q);
                try (PackageInstaller.Session x = p.openSession(id)) { try (InputStream in = new FileInputStream(f); OutputStream o = x.openWrite("NeonBox", 0, f.length())) { byte[] b = new byte[1 << 16]; int k; while ((k = in.read(b)) > 0) o.write(b, 0, k); x.fsync(o); } x.commit(PendingIntent.getBroadcast(a.getApplicationContext(), id, new Intent(ACTION).setPackage(a.getPackageName()), PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT).getIntentSender()); } session = id; }
            catch (IOException | RuntimeException e) { android.util.Log.w("NeonBox", "install", e); if (id > 0) try { p.abandonSession(id); } catch (RuntimeException x) { } a.send("toast", T.why(e, "upd_fail")); } finally { GIVING.set(false); } } }.start(); }
    private static BroadcastReceiver ear;
    private static synchronized void hear(Context c) { if (ear != null) return; ear = new BroadcastReceiver() { @Override public void onReceive(Context x, Intent i) { int r = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE); MainActivity a = MainActivity.live(); if (a == null || r == PackageInstaller.STATUS_SUCCESS || r == PackageInstaller.STATUS_FAILURE_ABORTED) return; Intent q = r == PackageInstaller.STATUS_PENDING_USER_ACTION ? i.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class) : null; try { if (q != null) { a.startActivity(q); return; } } catch (RuntimeException e) { } android.util.Log.w("NeonBox", "install " + r + " " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)); a.send("toast", T.s("upd_fail")); } }; c.registerReceiver(ear, new IntentFilter(ACTION), Context.RECEIVER_NOT_EXPORTED); }
    private Update() {}
}
