package com.yd.smssync.sender;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

public class Prefs {

    public static class Item {
        public String id;
        public String addr;
        public String body;
        public long ts;
        public int tries;
    }

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    public static String targets(Context c) {
        return sp(c).getString("targets", "");
    }

    public static void setTargets(Context c, String v) {
        sp(c).edit().putString("targets", v).apply();
    }

    public static String peerName(Context c) {
        return sp(c).getString("peerName", "");
    }

    public static void setPeerName(Context c, String v) {
        sp(c).edit().putString("peerName", v == null ? "" : v).apply();
    }

    public static String secret(Context c) {
        return sp(c).getString("secret", "");
    }

    public static void setSecret(Context c, String v) {
        sp(c).edit().putString("secret", v).apply();
    }

    public static boolean filter(Context c) {
        return sp(c).getBoolean("filter", false);
    }

    public static void setFilter(Context c, boolean v) {
        sp(c).edit().putBoolean("filter", v).apply();
    }

    public static boolean boot(Context c) {
        return sp(c).getBoolean("boot", true);
    }

    public static void setBoot(Context c, boolean v) {
        sp(c).edit().putBoolean("boot", v).apply();
    }

    public static boolean enabled(Context c) {
        return sp(c).getBoolean("enabled", false);
    }

    public static void setEnabled(Context c, boolean v) {
        sp(c).edit().putBoolean("enabled", v).apply();
    }

    // 待发队列：id|addr|ts|tries|body
    public static List<Item> pending(Context c) {
        List<Item> out = new ArrayList<>();
        String raw = sp(c).getString("queue", "");
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\n")) {
            if (line.trim().isEmpty()) continue;
            String[] p = line.split("\\|", 5);
            if (p.length < 5) continue;
            try {
                Item it = new Item();
                it.id = p[0];
                it.addr = p[1];
                it.ts = Long.parseLong(p[2]);
                it.tries = Integer.parseInt(p[3]);
                it.body = p[4];
                out.add(it);
            } catch (Exception ignored) { }
        }
        return out;
    }

    public static void savePending(Context c, List<Item> list) {
        StringBuilder sb = new StringBuilder();
        for (Item it : list) {
            sb.append(it.id).append('|')
                    .append(it.addr).append('|')
                    .append(it.ts).append('|')
                    .append(it.tries).append('|')
                    .append(it.body.replace('\n', ' ').replace('|', '/'))
                    .append('\n');
        }
        sp(c).edit().putString("queue", sb.toString()).apply();
    }

    public static synchronized void addPending(Context c, Item it) {
        List<Item> l = pending(c);
        for (Item x : l) if (x.id.equals(it.id)) return;
        l.add(it);
        while (l.size() > 100) l.remove(0);
        savePending(c, l);
    }

    public static synchronized boolean hasPending(Context c, String id) {
        for (Item x : pending(c)) if (x.id.equals(id)) return true;
        return false;
    }

    public static synchronized void removePending(Context c, String id) {
        List<Item> l = pending(c);
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id.equals(id)) l.remove(i);
        savePending(c, l);
    }
}