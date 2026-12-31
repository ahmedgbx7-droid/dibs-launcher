package dev.dibs.launcher;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.graphics.Color;
import android.net.Uri;
import android.view.View;
import android.widget.RemoteViews;
import org.json.*;

/** Home screen widget; each placed instance shows one widget file. */
public class DibsWidget extends AppWidgetProvider {
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("widgets", Context.MODE_PRIVATE); }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { for (int id : ids) render(c, m, id); }
    @Override public void onDeleted(Context c, int[] ids) { for (int id : ids) prefs(c).edit().remove("w" + id).apply(); }

    static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (int id : m.getAppWidgetIds(new ComponentName(c, DibsWidget.class))) render(c, m, id);
    }

    static void render(Context c, AppWidgetManager m, int id) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, id,
                new Intent(c, PanelActivity.class), PendingIntent.FLAG_UPDATE_CURRENT));
        String name = prefs(c).getString("w" + id, "");
        JSONObject w;
        try { w = Widgets.read(c, name); }
        catch (Exception e) { w = new JSONObject(); name = "No widget file"; }
        int fg = color(w.optString("color"), Color.WHITE);
        if (w.has("background")) v.setInt(R.id.root, "setBackgroundColor", color(w.optString("background"), 0xEE111111));
        v.setTextViewText(R.id.title, w.optString("title", name));
        v.setTextViewText(R.id.text, w.optString("text"));
        v.setViewVisibility(R.id.text, w.has("text") ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.clock, w.optBoolean("clock") ? View.VISIBLE : View.GONE);
        for (int t : new int[]{R.id.title, R.id.text, R.id.clock}) v.setTextColor(t, fg);
        int[] buttons = {R.id.b1, R.id.b2, R.id.b3};
        JSONArray list = w.optJSONArray("buttons");
        for (int i = 0; i < buttons.length; i++) {
            JSONObject b = list == null ? null : list.optJSONObject(i);
            v.setViewVisibility(buttons[i], b == null ? View.GONE : View.VISIBLE);
            if (b == null) continue;
            v.setTextViewText(buttons[i], b.optString("label"));
            v.setTextColor(buttons[i], fg);
            if (b.has("tool") || b.has("calls")) {
                Intent ti = new Intent(c, ToolReceiver.class).putExtra("button", b.toString());
                v.setOnClickPendingIntent(buttons[i], PendingIntent.getBroadcast(c, id * 10 + i, ti,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
                continue;
            }
            Intent go = null;
            if (b.has("app")) go = c.getPackageManager().getLaunchIntentForPackage(b.optString("app"));
            else if (b.optString("url").startsWith("http")) go = new Intent(Intent.ACTION_VIEW, Uri.parse(b.optString("url")));
            if (go != null) v.setOnClickPendingIntent(buttons[i],
                    PendingIntent.getActivity(c, id * 10 + i, go, PendingIntent.FLAG_UPDATE_CURRENT));
        }
        m.updateAppWidget(id, v);
    }

    private static int color(String s, int fallback) {
        try { return Color.parseColor(s); } catch (Exception e) { return fallback; }
    }
}
