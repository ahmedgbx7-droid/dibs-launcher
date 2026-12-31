package dev.dibs.launcher;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

/** Full-page panel opened by tapping the widget: shows mail inbox and hub messages. */
public class PanelActivity extends Activity {
    private LinearLayout content;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("Dibs Panel");
        title.setTextSize(22);
        root.addView(title);

        Button refresh = new Button(this);
        refresh.setText("Refresh");
        refresh.setOnClickListener(v -> load());
        root.addView(refresh);

        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        setContentView(root);
        load();
    }

    private void addRow(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(15);
        t.setPadding(0, 12, 0, 12);
        content.addView(t);
    }

    private void load() {
        content.removeAllViews();
        addRow("Loading…");
        new Thread(() -> {
            String mailText;
            String hubText;
            try {
                android.content.SharedPreferences p = DibsClient.prefs(this);
                String address = p.getString("acc_address", "");
                String password = p.getString("acc_password", "");

                JSONObject mailArgs = new JSONObject();
                mailArgs.put("action", "list");
                mailArgs.put("address", address);
                mailArgs.put("password", password);
                mailArgs.put("limit", 10);
                mailText = DibsClient.call(this, "neutron_mail", mailArgs.toString());
            } catch (Exception e) {
                mailText = "Error: " + e.getMessage();
            }

            try {
                android.content.SharedPreferences p = DibsClient.prefs(this);
                String address = p.getString("acc_address", "");
                String password = p.getString("acc_password", "");

                JSONObject joinArgs = new JSONObject();
                joinArgs.put("action", "local_join");
                joinArgs.put("email", address);
                joinArgs.put("password", password);
                String joinRes = DibsClient.call(this, "hub", joinArgs.toString());
                String json = joinRes.substring(joinRes.indexOf('{'), joinRes.lastIndexOf('}') + 1);
                String token = new JSONObject(json).optString("token", "");

                JSONObject msgArgs = new JSONObject();
                msgArgs.put("action", "local_messages");
                msgArgs.put("token", token);
                hubText = DibsClient.call(this, "hub", msgArgs.toString());
            } catch (Exception e) {
                hubText = "Error: " + e.getMessage();
            }

            final String m = mailText;
            final String h = hubText;
            runOnUiThread(() -> {
                content.removeAllViews();
                addRow("📧 Inbox:\n" + m);
                addRow("\n💬 Hub:\n" + h);
            });
        }).start();
    }
}
