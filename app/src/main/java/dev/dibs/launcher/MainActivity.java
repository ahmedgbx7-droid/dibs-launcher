package dev.dibs.launcher;

import android.app.Activity;
import android.content.*;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;

public class MainActivity extends Activity {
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

        root.addView(button("4. Add widget file (JSON)", v -> startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 2)));
        root.addView(button("5. Dibs connection (MCP URL + token)", v -> showDibsSettings()));
        setContentView(root);
    }

    private void showDibsSettings() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);
        EditText url = new EditText(this);
        url.setHint("MCP URL");
        url.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        url.setText(DibsClient.prefs(this).getString("url", "http://127.0.0.1:8080/mcp"));
        EditText token = new EditText(this);
        token.setHint("Dibs token (from ~/.dibs/token)");
        token.setText(DibsClient.prefs(this).getString("token", ""));
        EditText address = new EditText(this);
        address.setHint("neutron.me address (e.g. ahmed@neutron.me)");
        address.setText(DibsClient.prefs(this).getString("acc_address", ""));
        EditText password = new EditText(this);
        password.setHint("neutron.me password");
        password.setText(DibsClient.prefs(this).getString("acc_password", ""));
        layout.addView(url);
        layout.addView(token);
        layout.addView(address);
        layout.addView(password);
        new android.app.AlertDialog.Builder(this)
                .setTitle("Dibs connection")
                .setView(layout)
                .setPositiveButton("Save", (d, w) -> {
                    DibsClient.prefs(this).edit()
                            .putString("url", url.getText().toString().trim())
                            .putString("token", token.getText().toString().trim())
                            .putString("acc_address", address.getText().toString().trim())
                            .putString("acc_password", password.getText().toString().trim())
                            .apply();
                    Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private Button button(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(l);
        return b;
    }

    private void importWidget(android.net.Uri uri) {
        try (android.database.Cursor c = getContentResolver().query(uri, null, null, null, null);
             java.io.InputStream in = getContentResolver().openInputStream(uri)) {
            String name = "widget";
            if (c != null && c.moveToFirst())
                name = c.getString(c.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME));
            name = name.replaceAll("(?i)\\.json$", "").replaceAll("[^\\p{L}\\p{N}_-]", "_");
            if (name.length() > 40) name = name.substring(0, 40);
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0 && out.size() <= 20000) out.write(buf, 0, n);
            Widgets.save(this, name, out.toString("UTF-8"));
            DibsWidget.updateAll(this);
            Toast.makeText(this, "Added: " + name + ". Now add the Dibs widget to your home screen.", Toast.LENGTH_LONG).show();
        } catch (Exception e) { Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show(); }
    }

    @Override protected void onActivityResult(int req, int result, Intent data) {
        if (req == 2 && result == RESULT_OK && data != null) importWidget(data.getData());
        if (req == 1 && result == RESULT_OK)
            startForegroundService(new Intent(this, CaptureService.class)
                    .putExtra("result", result).putExtra("data", data));
    }
}
