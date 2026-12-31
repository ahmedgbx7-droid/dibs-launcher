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
        root.addView(grid);
        setContentView(root);
    }

    private Button button(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(l);
        return b;
    }

    @Override protected void onActivityResult(int req, int result, Intent data) {
        if (req == 1 && result == RESULT_OK)
            startForegroundService(new Intent(this, CaptureService.class)
                    .putExtra("result", result).putExtra("data", data));
    }

    @Override public void onBackPressed() { }
}
