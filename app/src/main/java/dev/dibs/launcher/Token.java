package dev.dibs.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import java.security.SecureRandom;

final class Token {
    static synchronized String get(Context c) {
        SharedPreferences p = c.getSharedPreferences("dibs", Context.MODE_PRIVATE);
        String t = p.getString("token", null);
        if (t == null) {
            byte[] b = new byte[16];
            new SecureRandom().nextBytes(b);
            StringBuilder s = new StringBuilder();
            for (byte x : b) s.append(String.format("%02x", x & 255));
            t = s.toString();
            p.edit().putString("token", t).apply();
        }
        return t;
    }
}
