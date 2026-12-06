package com.yd.smssync.receiver;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

public class Store {

    public static class Msg {
        public String id;
        public String addr;
        public String body;
        public String code;
        public long ts;
        public boolean local;
        public boolean inserted;
    }

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    public static String secret(Context c) {
        return sp(c).getString("secret", "");
    }

    public static void setSecret(Context c, String v) {
        sp(c).edit().putString("secret", v).apply();
    }

    public static int port(Context c) {
        return sp(c).getInt("port", 8765);
    }

    public static void setPort(Context c, int v) {
        sp(c).edit().putInt("port", v).apply();
    }

    public static boolean autoCopy(Context c) {
        return sp(c).getBoolean("autocopy", false);
    }

    public static void setAutoCopy(Context c, boolean v) {
        sp(c).edit().putBoolean("autocopy", v).apply();
    }

    public static boolean enabled(Context c) {
        return sp(c).getBoolean("enabled", false);
    }

    public static void setEnabled(Context c, boolean v) {
        sp(c).edit().putBoolean("enabled", v).apply();
    }

    // ---- 最近消息：ts|local|inserted|addr|code|body ----

    public static List<Msg> recent(Context c) {
        List<Msg> out = new ArrayList<>();
        String raw = sp(c).getString("recent", "");
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\n")) {
            if (line.trim().isEmpty()) continue;
            String[] p = line.split("\\|", 6);
            if (p.length < 6) continue;
            try {
                Msg m = new Msg();
                m.ts = Long.parseLong(p[0]);
                m.local = "1".equals(p[1]);
                m.inserted = "1".equals(p[2]);
                m.addr = p[3];
                m.code = p[4];
                m.body = p[5];
                m.id = com.yd.smssync.common.Crypto.md5(m.addr + m.ts + m.body);
                out.add(m);
            } catch (Exception ignored) { }
        }
        return out;
    }

    public static synchronized void addRecent(Context c, Msg m) {
        List<Msg> l = recent(c);
        l.add(0, m);
        while (l.size() > 100) l.remove(l.size() - 1);
        StringBuilder sb = new StringBuilder();
        for (Msg x : l) {
            sb.append(x.ts).append('|')
                    .append(x.local ? 1 : 0).append('|')
                    .append(x.inserted ? 1 : 0).append('|')
                    .append(x.addr.replace('|', '/')).append('|')
                    .append(x.code == null ? "" : x.code).append('|')
                    .append(x.body.replace('\n', ' ').replace('|', '/'))
                    .append('\n');
        }
        sp(c).edit().putString("recent", sb.toString()).apply();
    }

    /** 最近 ms 毫秒内最新一条带验证码的消息 */
    public static Msg latest(Context c, long withinMs, String kw) {
        long now = System.currentTimeMillis();
        for (Msg m : recent(c)) {
            if (withinMs > 0 && now - m.ts > withinMs) continue;
            if (kw != null && !kw.isEmpty()
                    && !m.body.contains(kw) && !(m.code != null && m.code.contains(kw))) continue;
            if (m.code != null && !m.code.isEmpty()) return m;
        }
        return null;
    }

    // ---- 去重 ----

    public static synchronized boolean seen(Context c, String id) {
        String raw = sp(c).getString("seen", "");
        if (raw == null || raw.isEmpty()) return false;
        for (String s : raw.split("\n")) if (s.equals(id)) return true;
        return false;
    }

    public static synchronized void markSeen(Context c, String id) {
        String raw = sp(c).getString("seen", "");
        StringBuilder sb = new StringBuilder(id).append('\n');
        if (raw != null) {
            String[] arr = raw.split("\n");
            int keep = Math.min(arr.length, 200);
            for (int i = arr.length - keep; i < arr.length; i++) {
                if (!arr[i].isEmpty()) sb.append(arr[i]).append('\n');
            }
        }
        sp(c).edit().putString("seen", sb.toString()).apply();
    }
}