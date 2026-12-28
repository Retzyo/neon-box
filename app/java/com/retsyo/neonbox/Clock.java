package com.retsyo.neonbox;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.BatteryManager;
import android.text.format.DateFormat;
import android.view.*;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.*;

/** The phone's battery and the time, in the corner of a game. Android tells when either changes, and only while they are in sight, so in between they cost nothing. */
final class Clock extends TextView {
    private static final int PAPER = 0xFFF7E8D0, ICE = 0xFF58E6DF, ROSE = 0xFFFF4F7B; private final Cell cell; private final int gap; private boolean told;
    private final BroadcastReceiver news = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { if (Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())) cell.read(i); write(); } };

    Clock(Context c) {
        super(c); float d = c.getResources().getDisplayMetrics().density; gap = Math.round(4 * d); cell = new Cell(d); setTextSize(13); setTextColor(PAPER); setTextLocale(Locale.forLanguageTag(T.lang)); setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); setSingleLine(true); setIncludeFontPadding(false); setFallbackLineSpacing(false);
        GradientDrawable g = new GradientDrawable(); g.setColor(0xA0040A0D); g.setCornerRadius(5 * d); setBackground(g); setPadding(Math.round(7 * d), Math.round(2 * d), Math.round(7 * d), Math.round(2 * d)); setCompoundDrawablePadding(Math.round(5 * d)); }
    /** How much of the top it takes, so that the touch buttons can begin below. */
    int room() { measure(0, 0); return gap + getMeasuredHeight(); }

    @Override public void onVisibilityAggregated(boolean seen) {
        super.onVisibilityAggregated(seen); if (seen == told) return; told = seen; if (!seen) { getContext().unregisterReceiver(news); return; }
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK); f.addAction(Intent.ACTION_TIME_CHANGED); f.addAction(Intent.ACTION_TIMEZONE_CHANGED); f.addAction(Intent.ACTION_BATTERY_CHANGED); Intent now = getContext().registerReceiver(news, f); if (now != null) cell.read(now); write(); }
    private void write() {
        Locale l = getTextLocale(); String t = (cell.level < 0 ? "" : cell.level + "%  ") + new SimpleDateFormat(DateFormat.is24HourFormat(getContext()) ? "HH:mm" : DateFormat.getBestDateTimePattern(l, "hm"), l).format(new Date()); if (!t.contentEquals(getText())) setText(t);
        if (cell.level < 0 == (getCompoundDrawables()[0] != null)) setCompoundDrawablesWithIntrinsicBounds(cell.level < 0 ? null : cell, null, null, null); }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) { super.onLayout(changed, l, t, r, b); place(getRootWindowInsets()); }
    /** Turning the phone upside down moves the camera to the other side and changes nothing else. */
    @Override public WindowInsets onApplyWindowInsets(WindowInsets w) { place(getRootWindowInsets()); return super.onApplyWindowInsets(w); }
    void place(WindowInsets w) {
        if (w == null || !(getParent() instanceof View)) return; DisplayCutout c = w.getDisplayCutout(); RoundedCorner r = w.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT); List<Rect> l = c == null ? new ArrayList<Rect>() : c.getBoundingRects(); int[][] holes = new int[l.size()][]; for (int i = 0; i < holes.length; i++) { Rect o = l.get(i); holes[i] = new int[] {o.left, o.top, o.right, o.bottom}; }
        int[] p = Util.corner(((View) getParent()).getWidth(), getWidth(), getHeight(), gap, c == null ? 0 : c.getSafeInsetTop(), r == null ? 0 : r.getRadius(), holes); setX(p[0]); setY(p[1]); }

    /** The same little battery as at the top of the menu: full of light while charging, red when it is almost empty. */
    private static final class Cell extends Drawable {
        private final float d; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final RectF r = new RectF(); int level = -1; private boolean power;
        Cell(float density) { d = density; }
        void read(Intent i) { int n = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), of = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100), s = i.getIntExtra(BatteryManager.EXTRA_STATUS, 0); level = n < 0 || of <= 0 || !i.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true) ? -1 : Math.round(n * 100f / of); power = s == BatteryManager.BATTERY_STATUS_CHARGING || s == BatteryManager.BATTERY_STATUS_FULL; invalidateSelf(); }
        @Override public int getIntrinsicWidth() { return Math.round(21 * d); } @Override public int getIntrinsicHeight() { return Math.round(10 * d); }
        @Override public void draw(Canvas c) {
            Rect b = getBounds(); float w = 1.2f * d; p.setColor(PAPER); p.setStyle(Paint.Style.FILL); c.drawRoundRect(b.right - 1.6f * d, b.exactCenterY() - 1.8f * d, b.right, b.exactCenterY() + 1.8f * d, 0.8f * d, 0.8f * d, p); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(w); r.set(b.left, b.top, b.right - 2.4f * d, b.bottom); r.inset(w / 2, w / 2); c.drawRoundRect(r, 2.4f * d, 2.4f * d, p);
            r.inset(w / 2 + 1.1f * d, w / 2 + 1.1f * d); r.right = r.left + r.width() * level / 100f; p.setStyle(Paint.Style.FILL); p.setColor(power ? ICE : level <= 15 ? ROSE : PAPER); c.drawRoundRect(r, 0.9f * d, 0.9f * d, p); }
        @Override public void setAlpha(int a) { } @Override public void setColorFilter(ColorFilter f) { } @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
