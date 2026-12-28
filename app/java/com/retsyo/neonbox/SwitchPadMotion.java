package com.retsyo.neonbox;

import android.app.Activity;
import android.hardware.*;
import android.view.Surface;
import org.yuzu.yuzu_emu.features.input.NativeInput;

/** The phone's own movement as the first player's motion controls, also when a controller is connected. Units, axes and signs are those of Eden's own app. */
final class SwitchPadMotion implements SensorEventListener {
    private final Activity act; private final SensorManager man; private final float[] g = new float[3], a = new float[3]; private long last; private boolean on, flip;
    SwitchPadMotion(Activity c) { act = c; man = (SensorManager) c.getSystemService(android.content.Context.SENSOR_SERVICE); }
    synchronized void run(boolean yes) { if (yes == on || man == null) return; on = yes; if (!yes) { man.unregisterListener(this); return; } last = 0; for (int t : new int[] {Sensor.TYPE_GYROSCOPE, Sensor.TYPE_ACCELEROMETER}) { Sensor s = man.getDefaultSensor(t); if (s != null) man.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME); } }
    static void gyro(float[] v, boolean flip, float[] to) { float s = flip ? -1 / 6f : 1 / 6f; to[0] = v[1] * s; to[1] = -v[0] * s; to[2] = v[2] / 6f; }
    static void accel(float[] v, boolean flip, float[] to) { float s = (flip ? 1 : -1) / SensorManager.GRAVITY_EARTH; to[0] = v[1] * s; to[1] = -v[0] * s; to[2] = -v[2] / SensorManager.GRAVITY_EARTH; }
    @Override public void onAccuracyChanged(Sensor s, int n) {}
    @Override public void onSensorChanged(SensorEvent e) { feed(e.sensor.getType(), e.values, e.timestamp, act.getWindowManager().getDefaultDisplay().getRotation()); }
    void feed(int type, float[] v, long t, int rotation) {
        if (rotation == Surface.ROTATION_90) flip = true; else if (rotation == Surface.ROTATION_270) flip = false;
        if (type == Sensor.TYPE_GYROSCOPE) { gyro(v, flip, g); return; } if (type != Sensor.TYPE_ACCELEROMETER) return; accel(v, flip, a); long d = last == 0 ? 0 : (t - last) / 1000; last = t; if (d <= 0) return;
        // 0: the first player's controller. 8: the console itself, which some games ask instead.
        for (int p = 0; p <= 8; p += 8) NativeInput.onDeviceMotionEvent(p, d, g[0], g[1], g[2], a[0], a[1], a[2]); }
}
