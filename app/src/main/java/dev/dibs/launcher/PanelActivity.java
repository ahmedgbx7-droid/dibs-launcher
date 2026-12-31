package dev.dibs.launcher;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

/** Full-page panel opened by tapping the widget: read and send mail and hub messages. */
public class PanelActivity extends Activity {
    private LinearLayout content;
    private EditText mailTo, mailSubject, mailBody, hubText;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("Dibs Panel");
        title.setTextSize(24);
        title.setTextColor(Color.WHITE);
        title.setBackgroundColor(Color.rgb(109, 94, 252));
        title.setPadding(pad, pad, pad, pad);
        root.addView(title);

        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        setContentView(root);
        buildCompose();
        load();
    }

    private TextView text(String s, float size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0, 8, 0, 8);
        return t;
    }

    private void header(String s) {
        TextView t = text(s, 19, Color.rgb(109, 94, 252));
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        content.addView(t);
    }

    private EditText input(String hint, boolean multiline) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setPadding(16, 12, 16, 12);
        e.setBackgroundColor(Color.rgb(240, 240, 250));
        if (multiline) {
            e.setInputType(InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            e.setMinLines(3);
        }
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 4, 0, 4);
        e.setLayoutParams(lp);
        content.addView(e);
        return e;
    }

    private Button action(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(l);
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 4, 0, 10);
        b.setLayoutParams(lp);
        content.addView(b);
        return b;
    }

    private void card(String title, String subtitle, boolean unread) {
        TextView t = new TextView(this);
        String prefix = unread ? "🔵 " : "";
        t.setText(prefix + title + (subtitle.isEmpty() ? "" : String.valueOf((char) 10) + subtitle));
        t.setTextSize(16);
        t.setPadding(16, 14, 16, 14);
        t.setBackgroundColor(Color.rgb(240, 240, 250));
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 4, 0, 4);
        t.setLayoutParams(lp);
        content.addView(t);
    }

    private void buildCompose() {
        header("✉️ ابعت إيميل");
        mailTo = input("لـ (to@example.com)", false);
        mailSubject = input("العنوان", false);
        mailBody = input("رسالتك", true);
        action("📤 ابعت الإيميل", v -> sendMail());

        header("💬 ابعت في الهب");
        hubText = input("اكتب رسالتك للهب", true);
        action("📤 ابعت في الهب", v -> sendHub());

        action("🔄 تحديث القوائم", v -> load());
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    private void sendMail() {
        final String to = mailTo.getText().toString().trim();
        final String subject = mailSubject.getText().toString().trim();
        final String body = mailBody.getText().toString().trim();
        if (to.isEmpty() || body.isEmpty()) { toast("اكتب الـ To ونص الرسالة"); return; }
        new Thread(() -> {
            try {
                android.content.SharedPreferences p = DibsClient.prefs(PanelActivity.this);
                JSONObject args = new JSONObject();
                args.put("action", "send");
                args.put("from", p.getString("acc_address", ""));
                args.put("password", p.getString("acc_password", ""));
                args.put("to", to);
                args.put("subject", subject);
                args.put("body", body);
                DibsClient.call(PanelActivity.this, "neutron_mail", args.toString());
                runOnUiThread(() -> {
                    toast("✅ تم إرسال الإيميل");
                    mailTo.setText(""); mailSubject.setText(""); mailBody.setText("");
                    load();
                });
            } catch (final Exception e) {
                runOnUiThread(() -> toast("Error: " + e.getMessage()));
            }
        }).start();
    }

    private void sendHub() {
        final String text = hubText.getText().toString().trim();
        if (text.isEmpty()) { toast("اكتب الرسالة الأول"); return; }
        new Thread(() -> {
            try {
                android.content.SharedPreferences p = DibsClient.prefs(PanelActivity.this);
                String address = p.getString("acc_address", "");
                String password = p.getString("acc_password", "");
                JSONObject joinArgs = new JSONObject();
                joinArgs.put("action", "local_join");
                joinArgs.put("email", address);
                joinArgs.put("password", password);
                String joinRes = DibsClient.call(PanelActivity.this, "hub", joinArgs.toString());
                String json = joinRes.substring(joinRes.indexOf('{'), joinRes.lastIndexOf('}') + 1);
                String token = new JSONObject(json).optString("token", "");
                JSONObject sendArgs = new JSONObject();
                sendArgs.put("action", "local_send");
                sendArgs.put("token", token);
                sendArgs.put("text", text);
                DibsClient.call(PanelActivity.this, "hub", sendArgs.toString());
                runOnUiThread(() -> {
                    toast("✅ اتبعت في الهب");
                    hubText.setText("");
                    load();
                });
            } catch (final Exception e) {
                runOnUiThread(() -> toast("Error: " + e.getMessage()));
            }
        }).start();
    }

    private void load() {
        while (content.getChildCount() > 0) content.removeViewAt(0);
        buildCompose();
        new Thread(() -> {
            String mailRaw;
            String hubRaw;
            try {
                android.content.SharedPreferences p = DibsClient.prefs(PanelActivity.this);
                String address = p.getString("acc_address", "");
                String password = p.getString("acc_password", "");

                JSONObject mailArgs = new JSONObject();
                mailArgs.put("action", "list");
                mailArgs.put("address", address);
                mailArgs.put("password", password);
                mailArgs.put("limit", 20);
                mailRaw = DibsClient.call(PanelActivity.this, "neutron_mail", mailArgs.toString());

                JSONObject joinArgs = new JSONObject();
                joinArgs.put("action", "local_join");
                joinArgs.put("email", address);
                joinArgs.put("password", password);
                String joinRes = DibsClient.call(PanelActivity.this, "hub", joinArgs.toString());
                String json = joinRes.substring(joinRes.indexOf('{'), joinRes.lastIndexOf('}') + 1);
                String token = new JSONObject(json).optString("token", "");

                JSONObject msgArgs = new JSONObject();
                msgArgs.put("action", "local_messages");
                msgArgs.put("token", token);
                hubRaw = DibsClient.call(PanelActivity.this, "hub", msgArgs.toString());
            } catch (Exception e) {
                mailRaw = "Error: " + e.getMessage();
                hubRaw = "";
            }
            final String m = mailRaw;
            final String h = hubRaw;
            runOnUiThread(() -> {
                showMail(m);
                showHub(h);
            });
        }).start();
    }

    private void showMail(String raw) {
        header("📧 الإيميلات الواردة");
        if (raw.startsWith("Error")) {
            content.addView(text(raw, 15, Color.RED));
            return;
        }
        int count = 0;
        for (String line : raw.split("\n")) {
            String[] parts = line.split("[|]", 4);
            if (parts.length < 4) continue;
            for (int i = 0; i < parts.length; i++) parts[i] = parts[i].trim();
            count++;
            boolean unread = parts[1].equals("new");
            card(parts[3].isEmpty() ? "(بدون عنوان)" : parts[3], parts[2], unread);
        }
        if (count == 0) content.addView(text("📭 مفيش رسايل.", 16, Color.GRAY));
    }

    private void showHub(String raw) {
        header("💬 رسايل الهب");
        if (raw.isEmpty()) return;
        try {
            String json = raw.substring(raw.indexOf('{'), raw.lastIndexOf('}') + 1);
            JSONObject obj = new JSONObject(json);
            JSONArray msgs = obj.optJSONArray("messages");
            if (msgs == null || msgs.length() == 0) {
                content.addView(text("💬 مفيش رسايل جديدة في الهب.", 16, Color.GRAY));
                return;
            }
            for (int i = 0; i < msgs.length(); i++) {
                JSONObject msg = msgs.getJSONObject(i);
                card(msg.optString("from", "?"), msg.optString("text", ""), false);
            }
        } catch (Exception e) {
            content.addView(text("Error: " + e.getMessage(), 15, Color.RED));
        }
    }
}
