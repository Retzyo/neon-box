package com.retsyo.neonbox;

import android.content.Context;
import org.json.*;

/** Texts live in assets/lang.json so the menus and the game screen always agree. */
final class T {
    private static JSONObject cur, en; static String lang = "en";
    static void init(Context c, String want) { try { java.io.InputStream in = c.getAssets().open("lang.json"); String all; try { all = new String(Util.all(in), "UTF-8"); } finally { in.close(); } String l = Lang.pick(want, java.util.Locale.getDefault().getLanguage(), java.util.Locale.getDefault().getCountry()), t = Lang.part(all, l); lang = t != null ? l : "en"; en = new JSONObject(Lang.part(all, "en")); cur = t != null ? new JSONObject(t) : en; } catch (Exception e) { en = cur = new JSONObject(); } }
    static String s(String k, Object... a) { String v = cur.optString(k, en.optString(k, k)); for (int i = 0; i < a.length; i++) v = v.replace("{" + i + "}", String.valueOf(a[i])); return v; }
    /** Why something could not be installed or downloaded, or the given text when there is nothing better to say. */
    static String why(Throwable e, String other) { long more = Util.lacks(e); if (more >= 0) return more > 0 ? s("no_space_n", Util.size(more, java.util.Locale.forLanguageTag(lang))) : s("no_space"); String m = String.valueOf(e.getMessage()); return s(m.equals("checksum") ? "bad_checksum" : m.equals("limit") ? "err_limit" : m.matches("no_checksum|not_driver|newer_android") ? m : other); }
    private T() {}
}
