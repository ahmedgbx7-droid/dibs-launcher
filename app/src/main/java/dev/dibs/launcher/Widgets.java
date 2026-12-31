package dev.dibs.launcher;
import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** A widget is one JSON file in app storage. */
final class Widgets {
    static File file(Context c, String name) throws IOException {
        if (!name.matches("[\\p{L}\\p{N}_-]{1,40}")) throw new IOException("bad widget name");
        File dir = new File(c.getFilesDir(), "widgets");
        dir.mkdirs();
        return new File(dir, name + ".json");
    }
    static void save(Context c, String name, String json) throws IOException, JSONException {
        byte[] b = new JSONObject(json).toString().getBytes(StandardCharsets.UTF_8);
        if (b.length > 20000) throw new IOException("widget too big");
        try (OutputStream o = new FileOutputStream(file(c, name))) { o.write(b); }
    }
    static JSONObject read(Context c, String name) throws IOException, JSONException {
        File f = file(c, name);
        byte[] b = new byte[(int) f.length()];
        try (DataInputStream in = new DataInputStream(new FileInputStream(f))) { in.readFully(b); }
        return new JSONObject(new String(b, StandardCharsets.UTF_8));
    }
    static List<String> list(Context c) {
        List<String> names = new ArrayList<>();
        String[] files = new File(c.getFilesDir(), "widgets").list();
        if (files != null) for (String f : files) if (f.endsWith(".json")) names.add(f.substring(0, f.length() - 5));
        Collections.sort(names);
        return names;
    }
}
