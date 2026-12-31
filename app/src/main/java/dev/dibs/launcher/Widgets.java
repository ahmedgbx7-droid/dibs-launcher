package dev.dibs.launcher;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** A widget is one HTML file in app storage. Optional first-line hint: <!-- height:160 --> */
final class Widgets {
    static final int MAX = 90000;

    static File file(Context c, String name) throws IOException {
        if (!name.matches("[\\p{L}\\p{N}_-]{1,40}")) throw new IOException("bad widget name");
        File dir = new File(c.getFilesDir(), "widgets");
        dir.mkdirs();
        return new File(dir, name + ".html");
    }

    static void save(Context c, String name, String html) throws IOException {
        byte[] b = html.getBytes(StandardCharsets.UTF_8);
        if (b.length == 0 || b.length > MAX) throw new IOException("widget must be 1-90000 bytes");
        try (OutputStream o = new FileOutputStream(file(c, name))) { o.write(b); }
    }

    static List<String> list(Context c) {
        List<String> names = new ArrayList<>();
        String[] files = new File(c.getFilesDir(), "widgets").list();
        if (files != null) for (String f : files) if (f.endsWith(".html")) names.add(f.substring(0, f.length() - 5));
        Collections.sort(names);
        return names;
    }

    static String read(Context c, String name) throws IOException {
        File f = file(c, name);
        byte[] b = new byte[(int) f.length()];
        try (DataInputStream in = new DataInputStream(new FileInputStream(f))) { in.readFully(b); }
        return new String(b, StandardCharsets.UTF_8);
    }

    static int height(String html) {
        Matcher m = Pattern.compile("height:\\s*(\\d{2,3})\\s*-->").matcher(html);
        return m.find() ? Integer.parseInt(m.group(1)) : 160;
    }
}
