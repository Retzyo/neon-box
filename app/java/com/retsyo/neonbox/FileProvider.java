package com.retsyo.neonbox;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import java.io.*;

/** Hands one game or the report to another app, read-only, only through links this app creates. */
public final class FileProvider extends ContentProvider {
    /** Dots before the extension are replaced: Android's path patterns stop at the first one. The real name is still given by query(). */
    static Uri uri(Context c, File f) { String k = Util.key(f.getPath()); Store s = new Store(c); try (Util.Hold h = s.hold()) { org.json.JSONObject o = s.load("shared"); try { o.put(k, f.getPath()); } catch (org.json.JSONException e) { } s.save("shared", o); } return new Uri.Builder().scheme("content").authority(c.getPackageName() + ".files").appendPath(k).appendPath(Util.stem(f.getName()).replace('.', '_') + "." + Util.ext(f.getName())).build(); }
    private File file(Uri u) throws FileNotFoundException { if (u.getPathSegments().size() < 1) throw new FileNotFoundException(); String p = new Store(getContext()).load("shared").optString(u.getPathSegments().get(0), null); if (p == null) throw new FileNotFoundException(); return new File(p); }
    @Override public boolean onCreate() { return true; }
    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException { if (!"r".equals(mode)) throw new FileNotFoundException("read only"); return ParcelFileDescriptor.open(file(u), ParcelFileDescriptor.MODE_READ_ONLY); }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { try { File f = file(u); String[] cols = p == null ? new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : p; MatrixCursor c = new MatrixCursor(cols, 1); Object[] r = new Object[cols.length]; for (int i = 0; i < cols.length; i++) r[i] = OpenableColumns.DISPLAY_NAME.equals(cols[i]) ? f.getName() : OpenableColumns.SIZE.equals(cols[i]) ? (Object) f.length() : null; c.addRow(r); return c; } catch (FileNotFoundException e) { return null; } }
    @Override public String getType(Uri u) { return "application/octet-stream"; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; } @Override public int delete(Uri u, String s, String[] a) { return 0; } @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
