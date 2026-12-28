package com.retsyo.neonbox;

import android.app.Activity;
import android.content.Intent;
import android.os.*;

/** Waits in the menu process until the old game process is gone, then starts the game again. Shown as a plain black screen. */
public final class Relaunch extends Activity {
    @Override protected void onCreate(Bundle b) { super.onCreate(b); if (b != null) { finish(); return; } final Handler h = new Handler(Looper.getMainLooper()); final long t0 = SystemClock.uptimeMillis(); h.post(new Runnable() { @Override public void run() { int pid = Crash.gamePid(Relaunch.this); long t = SystemClock.uptimeMillis() - t0; if (pid > 0 && t < 4000) { h.postDelayed(this, 30); return; } if (pid > 0) android.os.Process.killProcess(pid); startActivity(new Intent(getIntent()).setClassName(Relaunch.this, getIntent().getStringExtra("screen")).setFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)); finish(); } }); }
}
