package dev.dibs.launcher;
import android.app.*;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

/** Shown when a widget is placed: choose which file it displays. */
public class PickActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setResult(RESULT_CANCELED);
        int id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
        String[] names = Widgets.list(this).toArray(new String[0]);
        if (id == 0 || names.length == 0) {
            Toast.makeText(this, "Add a widget file in Dibs Control first", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Choose widget").setItems(names, (d, i) -> {
            DibsWidget.prefs(this).edit().putString("w" + id, names[i]).apply();
            DibsWidget.render(this, AppWidgetManager.getInstance(this), id);
            setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id));
            finish();
        }).setOnCancelListener(d -> finish()).show();
    }
}
