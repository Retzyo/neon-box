package com.retsyo.neonbox;

import android.app.Activity;
import android.view.*;

/** Neon Box's game screen for the Xbox engine's activity, which has to live in another package. */
public final class XboxScreen {
    private final Play play; public XboxScreen(Activity a) { play = new Play(a); }
    public boolean open() { return play.open(); }
    public void show(SurfaceView v, ViewGroup into) { play.show(v, into); play.run(); }
    public void failed() { play.fail("start"); }
    public String[] arguments() { return ((Xbox) play.eng).arguments(); }
    public void resume() { play.onResume(); } public void pause() { play.onPause(); } public void destroy() { play.onDestroy(); } public void focus(boolean f) { play.onFocus(f); } public void config() { play.onConfig(); } public void back() { play.back(); }
    public boolean key(KeyEvent e) { return play.key(e); } public boolean motion(MotionEvent e) { return play.motion(e); }
    public void again(String key, String value) { play.again(key, value); }
}
