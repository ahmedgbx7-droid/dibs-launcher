package dev.dibs.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Calls Dibs MCP tools over HTTP. Connection settings in SharedPreferences "dibs_mcp". */
final class DibsClient {
    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("dibs_mcp", Context.MODE_PRIVATE);
    }

    static String call(Context c, String tool, String argsJson) throws IOException {
        String url = prefs(c).getString("url", "http://127.0.0.1:8080/mcp");
        String token = prefs(c).getString("token", "");
        if (token.isEmpty())
            throw new IOException("Dibs token not set. Open Dibs Control, item 5, and paste your token.");
        try {
            JSONObject body = new JSONObject();
            body.put("jsonrpc", "2.0");
            body.put("id", 1);
            body.put("method", "tools/call");
            JSONObject params = new JSONObject();
            params.put("name", tool);
            params.put("arguments", new JSONObject(argsJson == null ? "{}" : argsJson));
            body.put("params", params);

            HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
            con.setRequestMethod("POST");
            con.setConnectTimeout(5000);
            con.setReadTimeout(30000);
            con.setDoOutput(true);
            con.setRequestProperty("Content-Type", "application/json");
            con.setRequestProperty("Authorization", "Bearer " + token);
            try (java.io.OutputStream os = con.getOutputStream()) {
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }

            int code = con.getResponseCode();
            InputStream in = code >= 400 ? con.getErrorStream() : con.getInputStream();
            JSONObject res = new JSONObject(new String(readAll(in), StandardCharsets.UTF_8));
            if (res.has("error"))
                throw new IOException("Dibs error: " + res.getJSONObject("error").optString("message", "?"));
            JSONObject result = res.optJSONObject("result");
            if (result == null) throw new IOException("Bad response from Dibs");
            StringBuilder text = new StringBuilder();
            JSONArray content = result.optJSONArray("content");
            if (content != null)
                for (int i = 0; i < content.length(); i++)
                    text.append(content.getJSONObject(i).optString("text", ""));
            String result = text.length() > 0 ? text.toString() : "OK";
            int trailer = result.indexOf("[dibs]");
            if (trailer >= 0) result = result.substring(0, trailer).trim();
            return result;
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Dibs call failed: " + e.getMessage());
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        if (in == null) return new byte[0];
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        return out.toByteArray();
    }
}
