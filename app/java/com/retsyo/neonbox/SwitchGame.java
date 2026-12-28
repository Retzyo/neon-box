package com.retsyo.neonbox;

import org.json.*;
import java.io.*;

/** What this phone has learned about one Switch game: the picture size it keeps up with, and whether it hangs the GPU. */
final class SwitchGame {
    final String id; final boolean auto; final int listed, step; private final String setup; volatile boolean steady, precise;
    private final Store store; private final SwitchRecipe.Known known = new SwitchRecipe.Known(); private final SwitchRecipe.Meter meter = new SwitchRecipe.Meter();

    SwitchGame(Store s, String id, boolean auto) { this(s, id, auto, ""); }
    /** auto: the player left the quality to Neon Box. setup: what else decides the speed, as docked and the driver; when it changes, the search begins again. */
    SwitchGame(Store s, String id, boolean auto, String setup) {
        store = s; this.setup = setup; this.id = id; this.auto = auto; int[] g = null; try { InputStream in = s.ctx.getAssets().open("switch-games.tsv"); try { ByteArrayOutputStream o = new ByteArrayOutputStream(); Util.copy(in, o); g = SwitchRecipe.games(o.toString("UTF-8")).get(id); } finally { in.close(); } } catch (IOException e) { }
        listed = g == null ? 0 : g[0]; JSONObject n = note(s.load("switchgames")); known.top = (float) n.optDouble("top", 0); known.step = g == null ? 0 : g[1];
        if (setup.equals(n.opt("setup"))) { known.first = false; known.step = Math.max(0, Math.min(SwitchRecipe.LIGHT, n.optInt("step"))); known.settled = n.optBoolean("settled"); for (int i = 0; i < 3; i++) { known.usual[i] = (float) n.optDouble("fps" + i, 0); known.slow[i] = (float) n.optDouble("low" + i, 0); } }        // notes from before 1.6A have no set-up: they took the shaders of the first session for a slow game
        step = auto ? known.step : 0; steady = n.optBoolean("steady", SwitchRecipe.steady(id)); precise = n.optBoolean("precise"); }
    private JSONObject note(JSONObject all) { JSONObject n = all.optJSONObject(id); return n == null ? new JSONObject() : n; }
    synchronized void sample(float fps) { meter.add(fps); }
    /** Can be called many times in one session: it always starts from what was known when the game started. */
    synchronized void save() {
        if (!auto || !meter.enough()) return; try (Util.Hold h = store.hold()) { JSONObject all = store.load("switchgames"), n = note(all); SwitchRecipe.Known k = known.after(meter, listed);
        try { n.put("setup", setup).put("step", k.step).put("settled", k.settled).put("top", k.top); for (int i = 0; i < 3; i++) n.put("fps" + i, k.usual[i]).put("low" + i, k.slow[i]); all.put(id, n); } catch (JSONException e) { } store.save("switchgames", all); } }
    /** Next time without tiles; if it was already so, also with the engine's processor and GPU taking turns. */
    synchronized void gpuLost() { if (steady) precise = true; steady = true; try (Util.Hold h = store.hold()) { JSONObject all = store.load("switchgames"), n = note(all); try { all.put(id, n.put("steady", true).put("precise", precise)); } catch (JSONException e) { } store.save("switchgames", all); } }
}
