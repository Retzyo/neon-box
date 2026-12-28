package com.retsyo.neonbox;

import android.app.Activity;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.*;

/** Runs one game. It lives in its own process, so a crash never takes the library down with it. */
public final class GameActivity extends Activity {
    private Play play;
    @Override protected void onCreate(Bundle b) { super.onCreate(b); play = new Play(this); if (!play.open()) { play = null; finish(); return; } play.show(null, null); play.run(); }
    @Override protected void onResume() { super.onResume(); if (play != null) play.onResume(); }
    @Override protected void onPause() { super.onPause(); if (play != null) play.onPause(); }
    @Override protected void onDestroy() { super.onDestroy(); if (play != null) play.onDestroy(); }
    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (play != null) play.onFocus(f); }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); if (play != null) play.onConfig(); }
    @Override public void onBackPressed() { if (play != null) play.back(); }
    @Override public boolean dispatchKeyEvent(KeyEvent e) { return (play != null && play.key(e)) || super.dispatchKeyEvent(e); }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) { return (play != null && play.motion(e)) || super.dispatchGenericMotionEvent(e); }
}
