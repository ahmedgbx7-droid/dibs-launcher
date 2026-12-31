package dev.dibs.launcher;

import android.app.Activity;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    private static volatile MainActivity shown;
    private LinearLayout widgets;
    private ScrollView widgetArea;

    static void refresh() {
        MainActivity a = shown;
        if (a != null) a.runOnUiThread(a::loadWidgets);
    }

    private void loadWidgets() {
        for (int i = 0; i < widgets.getChildCount(); i++)
            ((android.webkit.WebView) widgets.getChildAt(i)).destroy();
        widgets.removeAllViews();
        for (String name : Widgets.list(this)) {
            try {
                String html = Widgets.read(this, name);
                android.webkit.WebView w = new android.webkit.WebView(this);
                w.getSettings().setJavaScriptEnabled(true);
                w.getSettings().setAllowFileAccess(false);
                w.getSettings().setAllowContentAccess(false);
                w.getSettings().setBlockNetworkLoads(true);
                w.setWebViewClient(new android.webkit.WebViewClient() {
                    @Override public boolean shouldOverrideUrlLoading(android.webkit.WebView v, String url) { return true; }
                });
                w.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);
                w.setOnLongClickListener(v -> {
                    new android.app.AlertDialog.Builder(this).setTitle("Remove " + name + "?")
                            .setPositiveButton("Remove", (d, x) -> {
                                try { Widgets.file(this, name).delete(); } catch (java.io.IOException ignored) { }
                                loadWidgets();
                            }).setNegativeButton("Cancel", null).show();
                    return true;
                });
                widgets.addView(w, new LinearLayout.LayoutParams(-1,
                        (int) (Widgets.height(html) * getResources().getDisplayMetrics().density)));
            } catch (java.io.IOException e) { android.util.Log.w("Dibs", e); }
        }
        widgetArea.setVisibility(widgets.getChildCount() == 0 ? View.GONE : View.VISIBLE);
    }

    private void importWidget(android.net.Uri uri) {
        try (android.database.Cursor c = getContentResolver().query(uri, null, null, null, null);
             java.io.InputStream in = getContentResolver().openInputStream(uri)) {
            String name = "widget";
            if (c != null && c.moveToFirst())
                name = c.getString(c.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME));
            name = name.replaceAll("(?i)\\.html?$", "").replaceAll("[^\\p{L}\\p{N}_-]", "_");
            if (name.length() > 40) name = name.substring(0, 40);
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0 && out.size() <= Widgets.MAX) out.write(buf, 0, n);
            Widgets.save(this, name, out.toString("UTF-8"));
            loadWidgets();
        } catch (Exception e) { Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show(); }
    }

    @Override protected void onResume() { super.onResume(); shown = this; loadWidgets(); }
    @Override protected void onPause() { shown = null; super.onPause(); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.addView(button("1. Enable control (Accessibility)",
                v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        root.addView(button("2. Allow screenshots", v -> startActivityForResult(
                ((MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE)).createScreenCaptureIntent(), 1)));
        root.addView(button("3. Copy pairing token", v -> {
            ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                    .setPrimaryClip(ClipData.newPlainText("token", Token.get(this)));
            Toast.makeText(this, "Token copied", Toast.LENGTH_SHORT).show();
        }));

        root.addView(button("+ Add widget (HTML file)", v -> startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/html"), 2)));
        widgets = new LinearLayout(this);
        widgets.setOrientation(LinearLayout.VERTICAL);
        widgetArea = new ScrollView(this);
        widgetArea.addView(widgets);
        root.addView(widgetArea, new LinearLayout.LayoutParams(-1, 0, 1));

        final List<ResolveInfo> apps = getPackageManager().queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        Collections.sort(apps, new ResolveInfo.DisplayNameComparator(getPackageManager()));
        GridView grid = new GridView(this);
        grid.setNumColumns(4);
        grid.setAdapter(new BaseAdapter() {
            public int getCount() { return apps.size(); }
            public Object getItem(int i) { return apps.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View old, ViewGroup parent) {
                TextView t = old != null ? (TextView) old : new TextView(MainActivity.this);
                t.setGravity(Gravity.CENTER);
                t.setLines(2);
                t.setPadding(4, 24, 4, 24);
                android.graphics.drawable.Drawable icon = apps.get(i).loadIcon(getPackageManager());
                int s = (int) (48 * getResources().getDisplayMetrics().density);
                icon.setBounds(0, 0, s, s);
                t.setCompoundDrawables(null, icon, null, null);
                t.setText(apps.get(i).loadLabel(getPackageManager()));
                return t;
            }
        });
        grid.setOnItemClickListener((a, v, i, id) -> {
            android.content.pm.ActivityInfo info = apps.get(i).activityInfo;
            startActivity(new Intent().setClassName(info.packageName, info.name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        });
        root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    private Button button(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(l);
        return b;
    }

    @Override protected void onActivityResult(int req, int result, Intent data) {
        if (req == 2 && result == RESULT_OK && data != null) importWidget(data.getData());
        if (req == 1 && result == RESULT_OK)
            startForegroundService(new Intent(this, CaptureService.class)
                    .putExtra("result", result).putExtra("data", data));
    }

    @Override public void onBackPressed() { }
}
