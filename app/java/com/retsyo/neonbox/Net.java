package com.retsyo.neonbox;

import org.json.*;
import java.io.*;
import java.net.*;

/** Downloads over HTTPS from GitHub only. */
final class Net {
    static boolean trusted(String u) { try { URL x = new URL(u); String h = x.getHost(); return "https".equals(x.getProtocol()) && (h.equals("api.github.com") || h.equals("github.com") || h.endsWith(".githubusercontent.com")); } catch (MalformedURLException e) { return false; } }
    private static HttpURLConnection open(String u) throws IOException { for (int i = 0; i < 6; i++) { if (!trusted(u)) throw new IOException("untrusted address"); HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection(); c.setInstanceFollowRedirects(false); c.setConnectTimeout(15000); c.setReadTimeout(30000); c.setRequestProperty("User-Agent", "NeonBox"); int r = c.getResponseCode(); if (r >= 300 && r < 400) { String l = c.getHeaderField("Location"); c.disconnect(); if (l == null) throw new IOException("redirect"); u = new URL(new URL(u), l).toString(); continue; } if (r == 403 || r == 429) throw new IOException("limit"); if (r != 200) throw new IOException("http " + r); return c; } throw new IOException("redirects"); }
    static JSONArray releases(String repo, int n) throws IOException, JSONException { HttpURLConnection c = open("https://api.github.com/repos/" + repo + "/releases?per_page=" + n); InputStream in = c.getInputStream(); try { return new JSONArray(new String(Util.all(in), "UTF-8")); } finally { in.close(); c.disconnect(); } }
    /** digest is GitHub's own "sha256:..." for the file. Without one nothing is downloaded, and a file that does not match is thrown away. */
    static void download(String u, File to, String digest, Util.Progress p) throws IOException { if (!checkable(digest)) throw new IOException("no_checksum"); HttpURLConnection c = open(u); long total = c.getContentLengthLong(), done = 0; File t = new File(to.getPath() + ".part"); to.getParentFile().mkdirs();
        try { Util.room(to.getParentFile(), Math.max(0, total)); java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256"); InputStream in = c.getInputStream(); OutputStream o = new FileOutputStream(t); try { byte[] b = new byte[1 << 16]; int n; long last = 0; while ((n = in.read(b)) > 0) { o.write(b, 0, n); md.update(b, 0, n); done += n; if (done - last > 262144) { last = done; p.at(done, total); } } } finally { o.close(); in.close(); }
            if (total > 0 && done != total) throw new IOException("incomplete"); { StringBuilder h = new StringBuilder(); for (byte x : md.digest()) h.append(String.format("%02x", x & 255)); if (!h.toString().equalsIgnoreCase(digest.substring(7))) throw new IOException("checksum"); } to.delete(); if (!t.renameTo(to)) throw new IOException("write"); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IOException(e); } finally { t.delete(); c.disconnect(); } }
    static boolean checkable(String digest) { return digest != null && digest.matches("(?i)sha256:[0-9a-f]{64}"); }
    private Net() {}
}
