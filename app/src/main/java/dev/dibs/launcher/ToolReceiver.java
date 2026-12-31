package dev.dibs.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

/** Runs widget button tool calls (single call or sequence) in background and shows the result. */
public class ToolReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        final String button = i.getStringExtra("button");
        if (button == null) return;
        final PendingResult pr = goAsync();
        new Thread(() -> {
            String msg;
            try {
                msg = run(c, new JSONObject(button));
            } catch (Exception e) {
                msg = "Error — " + e.getMessage();
            }
            final String m = msg;
            new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(c, m, Toast.LENGTH_LONG).show());
            pr.finish();
        }).start();
    }

    private static String run(Context c, JSONObject button) throws Exception {
        String label = button.optString("label", "Dibs");
        if (button.has("calls")) {
            JSONArray calls = button.getJSONArray("calls");
            JSONArray results = new JSONArray();
            String last = "";
            for (int k = 0; k < calls.length(); k++) {
                JSONObject call = calls.getJSONObject(k);
                String args = resolveRefs(call.optJSONObject("args"), results);
                last = DibsClient.call(c, call.getString("tool"), args);
                results.put(parseQuietly(last));
            }
            return label + ":\n" + shorten(last);
        }
        String result = DibsClient.call(c, button.getString("tool"),
                button.optJSONObject("args") != null ? button.getJSONObject("args").toString() : "{}");
        return label + ":\n" + shorten(result);
    }

    /** Replaces "$N.field" string values with fields parsed from earlier call results. */
    private static String resolveRefs(JSONObject args, JSONArray results) throws Exception {
        if (args == null) return "{}";
        JSONObject copy = new JSONObject(args.toString());
        for (java.util.Iterator<String> it = copy.keys(); it.hasNext(); ) {
            String key = it.next();
            Object v = copy.get(key);
            if (v instanceof String && ((String) v).matches("\\$\\d+\\..+")) {
                String[] parts = ((String) v).substring(1).split("\\.", 2);
                int idx = Integer.parseInt(parts[0]);
                if (idx < results.length()) {
                    JSONObject r = results.optJSONObject(idx);
                    if (r != null) copy.put(key, r.optString(parts[1], ""));
                }
            }
        }
        return copy.toString();
    }

    private static JSONObject parseQuietly(String s) {
        try {
            int start = s.indexOf('{');
            int end = s.lastIndexOf('}');
            if (start >= 0 && end > start) return new JSONObject(s.substring(start, end + 1));
        } catch (Exception ignored) { }
        return new JSONObject();
    }

    private static String shorten(String s) {
        return s.length() > 600 ? s.substring(0, 600) + "…" : s;
    }
}
