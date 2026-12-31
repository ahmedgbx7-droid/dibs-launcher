package dev.dibs.launcher;

import android.accessibilityservice.*;
import android.content.Intent;
import android.graphics.*;
import android.os.Bundle;
import android.util.Base64;
import android.view.accessibility.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import org.json.*;

/** Screen control, served to Dibs on 127.0.0.1 only. Every request needs the token. */
public class DibsService extends AccessibilityService {
    private ServerSocket server;

    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { }

    @Override protected void onServiceConnected() {
        stopServer();
        try {
            server = new ServerSocket();
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 8767));
        } catch (IOException e) {
            android.util.Log.e("Dibs", "server", e);
            return;
        }
        final ServerSocket s = server;
        new Thread(() -> {
            while (!s.isClosed()) {
                try (Socket c = s.accept()) { serve(c); }
                catch (Exception e) { android.util.Log.w("Dibs", e); }
            }
        }).start();
    }

    private void stopServer() {
        try { if (server != null) server.close(); } catch (IOException ignored) { }
    }

    @Override public void onDestroy() { stopServer(); super.onDestroy(); }

    private static String line(InputStream in) throws IOException {
        StringBuilder s = new StringBuilder();
        int c;
        while ((c = in.read()) != -1 && c != '\n') {
            if (s.length() > 4096) throw new IOException("header too long");
            if (c != '\r') s.append((char) c);
        }
        return s.toString();
    }

    private void serve(Socket c) throws Exception {
        c.setSoTimeout(5000);
        InputStream in = new BufferedInputStream(c.getInputStream());
        line(in);
        String token = "", h;
        int length = 0;
        while (!(h = line(in)).isEmpty()) {
            String low = h.toLowerCase(java.util.Locale.ROOT);
            if (low.startsWith("x-token:")) token = h.substring(8).trim();
            if (low.startsWith("content-length:")) length = Integer.parseInt(h.substring(15).trim());
        }
        JSONObject res = new JSONObject();
        if (!token.equals(Token.get(this))) res.put("error", "bad token");
        else if (length < 0 || length > 100000) res.put("error", "bad length");
        else {
            byte[] body = new byte[length];
            new DataInputStream(in).readFully(body);
            try { run(new JSONObject(new String(body, StandardCharsets.UTF_8)), res); }
            catch (Exception e) { res.put("error", String.valueOf(e.getMessage())); }
        }
        byte[] out = res.toString().getBytes(StandardCharsets.UTF_8);
        OutputStream o = c.getOutputStream();
        o.write(("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: " + out.length
                + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        o.write(out);
        o.flush();
    }

    private void run(JSONObject q, JSONObject res) throws Exception {
        String a = q.optString("action");
        boolean ok = true;
        switch (a) {
            case "status":
                res.put("screenshots", CaptureService.instance != null);
                break;
            case "screenshot": {
                CaptureService cap = CaptureService.instance;
                if (cap == null) throw new Exception("Tap 'Allow screenshots' in Dibs Control first");
                int[] s = new int[4];
                byte[] jpg = cap.shot(q.optInt("max_width", 540), s);
                res.put("image", Base64.encodeToString(jpg, Base64.NO_WRAP));
                res.put("screen", s[0] + "x" + s[1]).put("image_size", s[2] + "x" + s[3]);
                break;
            }
            case "read_screen": {
                AccessibilityNodeInfo root = getRootInActiveWindow();
                if (root == null) throw new Exception("No readable window");
                JSONArray list = new JSONArray();
                walk(root, list, 0);
                res.put("package", String.valueOf(root.getPackageName())).put("elements", list);
                break;
            }
            case "tap": ok = gesture(q.getInt("x"), q.getInt("y"), q.getInt("x"), q.getInt("y"), 60); break;
            case "long_press": ok = gesture(q.getInt("x"), q.getInt("y"), q.getInt("x"), q.getInt("y"), 800); break;
            case "swipe":
                ok = gesture(q.getInt("x"), q.getInt("y"), q.getInt("x2"), q.getInt("y2"), q.optInt("ms", 300));
                break;
            case "type": {
                AccessibilityNodeInfo f = findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                if (f == null) throw new Exception("No focused text field; tap one first");
                Bundle b = new Bundle();
                b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, q.getString("text"));
                ok = f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
                break;
            }
            case "back": ok = performGlobalAction(GLOBAL_ACTION_BACK); break;
            case "home": ok = performGlobalAction(GLOBAL_ACTION_HOME); break;
            case "recents": ok = performGlobalAction(GLOBAL_ACTION_RECENTS); break;
            case "notifications": ok = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS); break;
            case "list_apps": {
                JSONObject apps = new JSONObject();
                for (android.content.pm.ResolveInfo r : getPackageManager().queryIntentActivities(
                        new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0))
                    apps.put(r.activityInfo.packageName, r.loadLabel(getPackageManager()).toString());
                res.put("apps", apps);
                break;
            }
            case "open_app": {
                Intent i = getPackageManager().getLaunchIntentForPackage(q.getString("package"));
                if (i == null) throw new Exception("App not found");
                startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                break;
            }
            case "widget_add":
                Widgets.save(this, q.getString("name"), q.get("widget").toString());
                DibsWidget.updateAll(this);
                break;
            case "widget_remove":
                ok = Widgets.file(this, q.getString("name")).delete();
                DibsWidget.updateAll(this);
                break;
            case "widget_list": res.put("widgets", new JSONArray(Widgets.list(this))); break;
            default: throw new Exception("Unknown action: " + a);
        }
        res.put("ok", ok);
    }

    private void walk(AccessibilityNodeInfo n, JSONArray list, int depth) throws JSONException {
        if (n == null || list.length() >= 250 || depth > 40) return;
        CharSequence text = n.getText(), desc = n.getContentDescription();
        if (n.isVisibleToUser() && (text != null || desc != null || n.isClickable() || n.isEditable() || n.isScrollable())) {
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            JSONObject o = new JSONObject().put("x", r.centerX()).put("y", r.centerY());
            if (text != null) o.put("text", n.isPassword() ? "***" : text.toString());
            if (desc != null) o.put("desc", desc.toString());
            if (n.getViewIdResourceName() != null) o.put("id", n.getViewIdResourceName());
            if (n.isClickable()) o.put("click", true);
            if (n.isEditable()) o.put("edit", true);
            if (n.isScrollable()) o.put("scroll", true);
            list.put(o);
        }
        for (int i = 0; i < n.getChildCount(); i++) walk(n.getChild(i), list, depth + 1);
    }

    private boolean gesture(int x, int y, int x2, int y2, int ms) throws InterruptedException {
        Path p = new Path();
        p.moveTo(x, y);
        if (x != x2 || y != y2) p.lineTo(x2, y2);
        final CountDownLatch latch = new CountDownLatch(1);
        final boolean[] done = new boolean[1];
        boolean sent = dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, Math.max(1, Math.min(ms, 10000)))).build(),
                new GestureResultCallback() {
                    @Override public void onCompleted(GestureDescription g) { done[0] = true; latch.countDown(); }
                    @Override public void onCancelled(GestureDescription g) { latch.countDown(); }
                }, null);
        return sent && latch.await(12, TimeUnit.SECONDS) && done[0];
    }
}
