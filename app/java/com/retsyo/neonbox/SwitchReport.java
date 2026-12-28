package com.retsyo.neonbox;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

/** One zip with everything that helps to find out why a Switch game does not run, put in Download/Neon Box. Report.clean goes over every text in it. Nothing is sent: the person shares it, or not. */
final class SwitchReport {
    private static final String[] PHASE = {"console_fps", "game_fps", "frame_time", "speed"};
    /** Slow: not on the screen's thread. */
    static Uri make(Store s) throws IOException {
        File log = new File(s.root, "switch/log/eden_log.txt"); String eden = Report.cut(log, 512 << 10, 1536 << 10); Context c = s.ctx;
        ContentValues v = new ContentValues(); v.put("_display_name", "neon-box-switch-" + new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".zip"); v.put("mime_type", "application/zip"); v.put("relative_path", "Download/Neon Box"); Uri u = c.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v); if (u == null) throw new IOException("write");
        boolean ok = false; try { OutputStream out = c.getContentResolver().openOutputStream(u); if (out == null) throw new IOException("write"); ZipOutputStream z = new ZipOutputStream(out); try {
            put(z, "info.txt", info(s, eden)); put(z, "eden_log.txt", eden); put(z, "eden_log.old.txt", Report.cut(new File(log.getPath() + ".old.txt"), 128 << 10, 512 << 10)); put(z, "last-game.txt", Report.cut(new File(s.logs, "last-game.txt"), 32 << 10, 128 << 10)); String own = Util.ownLog(); put(z, "app.txt", own.substring(Math.max(0, own.length() - (512 << 10)))); } finally { z.close(); } ok = true; return u; }
        finally { if (!ok) c.getContentResolver().delete(u, null, null); } }
    private static void put(ZipOutputStream z, String n, String t) throws IOException { if (t == null || t.isEmpty()) return; z.putNextEntry(new ZipEntry(n)); z.write(Report.clean(t).getBytes("UTF-8")); z.closeEntry(); }
    /** Android's own list of apps to share with. */
    static Intent share(Uri u) { Intent i = new Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); i.setClipData(ClipData.newRawUri("", u)); return Intent.createChooser(i, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); }

    private static String find(String log, String re) { java.util.regex.Matcher m = java.util.regex.Pattern.compile(re).matcher(log); return m.find() ? m.group(1) : "not in the log"; }
    static String info(Store s, String eden) {
        JSONObject d = Device.info(s), g = s.load("switchrun"), set = s.settings(), notes = s.load("switchgames"), f = s.load("lastfault"); StringBuilder b = new StringBuilder(); Context c = s.ctx; String v = "?"; try { v = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Exception e) { }
        row(b, "Neon Box", v + ", written " + new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date())); row(b, "Phone", d.optString("model") + ", " + d.optString("soc") + ", Android " + d.optString("android") + ", " + d.optLong("ram") + " MB"); row(b, "GPU", d.optString("gpu")); row(b, "Driver in the settings", driver(s, set.optString("driver")));
        try { Intent i = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)); PowerManager p = (PowerManager) c.getSystemService(Context.POWER_SERVICE); ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo(); ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(m);
            row(b, "Now", "battery " + (i == null ? "?" : i.getIntExtra("level", -1) + "%, " + i.getIntExtra("temperature", 0) / 10f + " C") + ", heat level " + p.getCurrentThermalStatus() + ", power saving " + p.isPowerSaveMode() + ", free memory " + (m.availMem >> 20) + " MB, free storage " + (s.root.getUsableSpace() >> 20) + " MB"); } catch (RuntimeException e) { }
        b.append("\nTHE LAST SWITCH GAME\n"); row(b, "Game", g.optString("rom") + "  " + g.optString("id")); row(b, "Closed itself", g.has("quit") ? "yes, code " + g.optString("quit") : "not seen"); row(b, "Its file", g.optString("file", "not checked")); row(b, "Loaded", find(eden, "Loading (.{1,120}? \\([0-9A-Fa-f]{16}\\)) \\.\\.\\.")); row(b, "Update applied", find(eden, "ExeFS: Update \\(([^)]*)\\) applied")); row(b, "Updates and add-ons offered", g.opt("extras")); row(b, "Firmware", s.load("switchinfo").optString("fw").isEmpty() ? "none" : s.load("switchinfo").optString("fw"));
        row(b, "Engine", g.optString("engine")); row(b, "Keys older than the firmware", g.opt("old_keys")); row(b, "Driver used", driver(s, g.optString("driver"))); row(b, "Last seen doing", g.optString("stage") + (g.has("dark") ? "; " + g.optString("dark") : "")); row(b, "Picture seen", g.opt("picture_seen") + ", first after " + g.optString("first_picture_after_s", "-") + " s, running for " + g.optString("running_s", "0") + " s"); for (String k : PHASE) row(b, "Last " + k, g.opt(k)); row(b, "Shaders being built", g.opt("shaders_building"));
        row(b, "Compatible mode", g.opt("careful")); row(b, "Threads on fast cores", g.opt("pin")); row(b, "Motion", g.opt("motion")); row(b, "Fast-forward", g.opt("fast_forward")); row(b, "Stable GPU mode", g.opt("sysmem")); row(b, "Picture size", g.optString("size")); row(b, "Engine settings", g.opt("settings")); row(b, "Learned about it", notes.opt(g.optString("id"))); row(b, "Power", set.optString("power", "balanced")); row(b, "Quality", set.opt("quality.switch"));
        if (f.has("why")) row(b, "Last error", f.optString("why") + " / " + f.optString("detail") + " in " + f.optString("name") + " (" + f.optString("sys") + ")");
        try { int n = 0; for (ApplicationExitInfo i : ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getHistoricalProcessExitReasons(null, 0, 12)) if (i.getProcessName().endsWith(":game") && n++ < 4) row(b, "Game process ended", new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(i.getTimestamp())) + ", reason " + i.getReason() + ", status " + i.getStatus() + ", " + i.getDescription()); } catch (RuntimeException e) { }
        String last = Report.last(eden, 12); if (!last.isEmpty()) b.append("\nTHE ENGINE'S LAST LINES\n").append(last).append('\n'); return b.toString(); }
    private static void row(StringBuilder b, String k, Object v) { b.append(k).append(": ").append(v == null ? "-" : v).append('\n'); }
    private static String driver(Store s, String id) { if (id.isEmpty()) return "automatic, or the phone's own"; JSONObject m = Drivers.meta(new File(s.drivers, id)); return m == null ? "missing" : m.optString("name") + ", " + m.optString("driverVersion"); }
    private SwitchReport() {}
}
