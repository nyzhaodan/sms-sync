package com.yd.smssync.sender;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import com.yd.smssync.common.Crypto;
import com.yd.smssync.common.Log2;
import com.yd.smssync.common.OTP;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 直接盯系统短信库（content://sms）来抓新短信。
 * MIUI 等 ROM 会拦截静态广播，靠 ContentObserver 更稳。
 */
public class SmsWatcher {

    private static final Uri URI_SMS = Uri.parse("content://sms");
    private static ContentObserver observer;
    private static volatile long lastId = Long.MIN_VALUE;

    public static synchronized void start(Context ctx) {
        if (observer != null) return;
        try {
            observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange) {
                    try {
                        scan(ctx);
                    } catch (Throwable t) {
                        Log2.add("监听异常 " + t.getClass().getSimpleName());
                    }
                }
            };
            ctx.getContentResolver().registerContentObserver(URI_SMS, true, observer);
            Log2.add("短信库监听已启动");
        } catch (Throwable t) {
            Log2.add("监听注册失败 " + t);
        }
        try {
            scan(ctx);
        } catch (Throwable ignored) { }
    }

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    /** 扫一遍短信库，把 _id 比上次大的收件短信入队 */
    public static synchronized void scan(Context ctx) {
        long last = sp(ctx).getLong("lastSmsId", -1L);
        List<Row> rows = new ArrayList<>();
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(URI_SMS,
                    new String[]{"_id", "address", "body", "date", "type"},
                    "type=1", null, "date DESC, _id DESC");
            if (c == null) return;
            while (c.moveToNext()) {
                Row r = new Row();
                r.id = c.getLong(0);
                r.addr = c.getString(1);
                r.body = c.getString(2);
                r.date = c.getLong(3);
                if (r.body == null) r.body = "";
                r.body = r.body.trim();
                if (r.body.isEmpty()) continue;
                if (last >= 0 && r.id <= last) break;
                rows.add(r);
            }
        } catch (Throwable t) {
            Log2.add("读短信库失败 " + t.getClass().getSimpleName());
            return;
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignored) { }
        }

        if (last < 0) {
            // 首次运行：只记基线，不把历史短信全推一遍
            long max = 0;
            for (Row r : rows) if (r.id > max) max = r.id;
            sp(ctx).edit().putLong("lastSmsId", max).apply();
            Log2.add("已建立短信基线 #" + max);
            return;
        }
        if (rows.isEmpty()) return;

        Collections.sort(rows, new Comparator<Row>() {
            @Override
            public int compare(Row a, Row b) {
                return Long.compare(a.id, b.id);
            }
        });

        boolean got = false;
        long max = last;
        for (Row r : rows) {
            if (r.id > max) max = r.id;
            String addr = r.addr == null ? "未知号码" : r.addr;
            if (Prefs.filter(ctx) && !OTP.isOtp(r.body)) {
                Log2.add("跳过非验证码短信 " + addr);
                continue;
            }
            Prefs.Item it = new Prefs.Item();
            it.ts = r.date > 0 ? r.date : System.currentTimeMillis();
            it.id = Crypto.md5(addr + "|" + it.ts + "|" + r.body);
            it.addr = addr;
            it.body = r.body;
            if (Prefs.hasPending(ctx, it.id)) continue;
            Prefs.addPending(ctx, it);
            Log2.add("捕获短信 " + addr + " 长度" + r.body.length());
            got = true;
        }
        sp(ctx).edit().putLong("lastSmsId", max).apply();

        if (got) {
            // 网络请求不能在主线程（ContentObserver 回调在主线程）
            Thread t = new Thread(() -> {
                try {
                    SenderService.flush(ctx.getApplicationContext());
                } catch (Throwable e) {
                    Log2.add("立即同步失败 " + e.getClass().getSimpleName());
                }
            }, "watcher-flush");
            t.setDaemon(true);
            t.start();
        }
    }

    static class Row {
        long id;
        String addr;
        String body;
        long date;
    }
}