package kr.co.iefriends.pcsx2;

/** The PlayStation 2 engine can go online for achievements. Neon Box does not offer that, so every request fails quietly. */
public class HttpClient { public static class Response { public int statusCode = -1; public String contentType = ""; public byte[] data = new byte[0]; } public static Response doRequest(String url, String method, byte[] post, String userAgent, int timeout) { return new Response(); } }
