package com.yd.smssync.common;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/** 内存日志，UI 实时显示，最多保留 120 条。 */
public class Log2 {

    private static final ArrayDeque<String> LINES = new ArrayDeque<>();
    private static final SimpleDateFormat FMT = new SimpleDateFormat("HH:mm:ss", Locale.CHINA);

    public static void add(String s) {
        String line = FMT.format(new Date()) + "  " + s;
        synchronized (LINES) {
            LINES.addLast(line);
            while (LINES.size() > 120) LINES.removeFirst();
        }
    }

    public static String dump() {
        StringBuilder sb = new StringBuilder();
        synchronized (LINES) {
            for (String s : LINES) sb.append(s).append('\n');
        }
        return sb.toString();
    }

    public static void clear() {
        synchronized (LINES) { LINES.clear(); }
    }
}