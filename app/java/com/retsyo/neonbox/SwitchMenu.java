package com.retsyo.neonbox;

import org.json.*;
import java.util.*;

/** The settings one Switch game can have. Its page and the menu inside the game show these same rows, and Switch.start reads the same keys. */
final class SwitchMenu {
    /** kv: "opt.<key>" as Play.prepare puts them together; "drivers" is what Drivers.choices gives, on phones that can change theirs; "engines" is SwitchEngine.have. */
    static JSONArray rows(Map<String, String> kv) {
        JSONArray r = new JSONArray(); String[] on = Engine.onOff();
        r.put(row(kv, "docked", "", "0", "0", T.s("o_handheld"), "1", T.s("o_tv")));
        r.put(row(kv, "accuracy", "o_accuracy", "-1", "-1", T.s("o_auto"), "0", T.s("o_fast"), "1", T.s("o_medium"), "2", T.s("o_high")));
        r.put(row(kv, "async", "o_shaders", "", "", T.s("o_auto"), "1", T.s("o_sh_smooth"), "0", T.s("o_sh_exact")));
        r.put(row(kv, "stable", "o_stable", "", "", T.s("o_auto"), "0", T.s("off"), "1", T.s("on")));
        r.put(row(kv, "motion", "", "1", on)); r.put(row(kv, "pin", "o_cores", "1", on)); r.put(row(kv, "compat", "", "0", on)); String have = Engine.get(kv, "engines", ""); if (have.length() > 1) { String[] l = new String[2 + have.length() * 2]; l[0] = ""; l[1] = T.s("o_auto"); for (int i = 0; i < have.length(); i++) { char c = have.charAt(i); l[2 + i * 2] = "" + c; l[3 + i * 2] = c == '1' ? "Lemon 2.1" : c == '0' ? "Eden 0.2.1" : "Hokkaido 0.8.1 (Switch 2)"; } r.put(row(kv, "engine", "", "", l)); }
        if (kv.containsKey("drivers")) try { JSONArray c = new JSONArray(kv.get("drivers")); String[] l = new String[c.length()]; boolean there = false; String now = Engine.get(kv, "opt.driver", ""); for (int i = 0; i < l.length; i++) { l[i] = c.getString(i); there |= i % 2 == 0 && l[i].equals(now); } JSONObject o = row(kv, "driver", "drv", "", l); r.put(o.put("v", there ? now : "")); } catch (JSONException e) { } return r; }
    private static JSONObject row(Map<String, String> kv, String k, String label, String d, String... choices) { JSONObject o = Engine.row(k, T.s(label.isEmpty() ? "o_" + k + "_t" : label), Engine.get(kv, "opt." + k, d), choices); try { o.put("d", T.s("o_" + k + "_d")); } catch (JSONException e) { } return o; }
}
