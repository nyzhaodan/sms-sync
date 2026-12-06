package com.yd.smssync.receiver;

import android.app.Notification;
import android.app.Service;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;

import com.yd.smssync.common.Crypto;
import com.yd.smssync.common.Json;
import com.yd.smssync.common.Log2;
import com.yd.smssync.common.OTP;

/** 前台服务：对内网提供 HTTP 接口 + 接收推送。 */
public class PushService extends Service {

    public static volatile boolean RUNNING = false;
    public static volatile String LAST_ERROR = "";
    private static final int NOTIF_ID = 2001;

    private HttpServer server;
    private WifiManager.WifiLock wifiLock;
    private android.os.PowerManager.WakeLock wakeLock;
    private volatile boolean startRetry = true;

    @Override
    public void onCreate() {
        super.onCreate();
        RUNNING = true;
        Notifier.ensureChannels(this);
        startForegroundCompat();
        acquireWifiLock();
        startServer();
        try {
            com.yd.smssync.common.Discovery.startResponder("receiver", Store.port(this));
        } catch (Throwable ignored) { }
    }

    private void startServer() {
        if (server != null) server.stop();
        server = null;
        final int port = Store.port(this);
        Thread t = new Thread(() -> {
            while (startRetry) {
                try {
                    HttpServer s = new HttpServer(port, this::route);
                    s.start();
                    server = s;
                    LAST_ERROR = "";
                    Log2.add("HTTP 服务已启动，端口 " + port);
                    return;
                } catch (Throwable e) {
                    LAST_ERROR = "端口 " + port + " 启动失败：" + e.getClass().getSimpleName();
                    Log2.add(LAST_ERROR + "，10 秒后重试");
                    try { Thread.sleep(10000); } catch (InterruptedException ignored) { return; }
                }
            }
        }, "http-start");
        t.setDaemon(true);
        t.start();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "restart".equals(intent.getAction())) {
            startServer();
        }
        return START_STICKY;
    }

    // ---------------- 路由 ----------------

    private String route(String method, String path, String query, String body) throws Exception {
        if ("/api/health".equals(path)) {
            return "{\"ok\":true,\"app\":\"sms-receiver\",\"default\":"
                    + InboxWriter.isDefaultSms(this) + ",\"ts\":" + System.currentTimeMillis() + "}";
        }
        if ("/api/latest".equals(path)) {
            long within = num(query, "within", 1800) * 1000L;
            String kw = str(query, "kw");
            Store.Msg m = Store.latest(this, within, kw);
            if (m == null) return "{\"ok\":true,\"found\":false}";
            return "{\"ok\":true,\"found\":true,\"code\":" + q(m.code)
                    + ",\"addr\":" + q(m.addr)
                    + ",\"ts\":" + m.ts
                    + ",\"body\":" + q(m.body) + "}";
        }
        if ("/api/list".equals(path)) {
            int limit = (int) num(query, "limit", 20);
            StringBuilder sb = new StringBuilder("{\"ok\":true,\"items\":[");
            int n = 0;
            for (Store.Msg m : Store.recent(this)) {
                if (n >= limit) break;
                if (n > 0) sb.append(',');
                sb.append("{\"ts\":").append(m.ts)
                        .append(",\"addr\":").append(q(m.addr))
                        .append(",\"code\":").append(q(m.code))
                        .append(",\"local\":").append(m.local)
                        .append(",\"body\":").append(q(m.body))
                        .append('}');
                n++;
            }
            sb.append("]}");
            return sb.toString();
        }
        if ("/api/push".equals(path)) {
            if (!"POST".equals(method)) return "{\"ok\":false,\"err\":\"need POST\"}";
            return handlePush(this, body);
        }
        return "{\"ok\":false,\"err\":\"not found\"}";
    }

    // ---------------- 推送处理 ----------------

    public static String handlePush(Context ctx, String json) {
        try {
            if (json == null || json.trim().isEmpty()) return "{\"ok\":false,\"err\":\"empty body\"}";

            String id = Json.str(json, "id");
            String addr = Json.str(json, "addr");
            long ts = Json.num(json, "ts", System.currentTimeMillis());
            String iv = Json.str(json, "iv");
            String secret = Store.secret(ctx);

            String body;
            if (iv != null) {
                if (secret == null || secret.isEmpty()) {
                    return "{\"ok\":false,\"err\":\"receiver has no secret, cannot decrypt\"}";
                }
                try {
                    body = Crypto.decrypt(secret, iv, Json.str(json, "ct"), Json.str(json, "sig"));
                } catch (Exception e) {
                    return "{\"ok\":false,\"err\":\"decrypt failed\"}";
                }
            } else {
                if (secret != null && !secret.isEmpty()) {
                    return "{\"ok\":false,\"err\":\"receiver requires encrypted payload\"}";
                }
                body = Json.str(json, "body");
            }

            if (body == null || body.isEmpty()) return "{\"ok\":false,\"err\":\"no body\"}";
            if (addr == null || addr.isEmpty()) addr = "未知号码";
            if (id == null || id.isEmpty()) id = Crypto.md5(addr + "|" + ts + "|" + body);

            if (Store.seen(ctx, id)) return "{\"ok\":true,\"dup\":true}";
            Store.markSeen(ctx, id);

            boolean inserted = InboxWriter.insert(ctx, addr, body, ts);
            String code = OTP.extract(body);

            Notifier.show(ctx, id, addr, body, code, inserted);

            Store.Msg m = new Store.Msg();
            m.id = id;
            m.addr = addr;
            m.body = body;
            m.code = code;
            m.ts = ts;
            m.local = false;
            m.inserted = inserted;
            Store.addRecent(ctx, m);

            if (Store.autoCopy(ctx) && code != null) copyToClipboard(ctx, code);

            Log2.add("收到推送 " + addr + (installed(inserted)) + (code != null ? " 验证码 " + code : ""));
            return "{\"ok\":true,\"dup\":false,\"inserted\":" + inserted
                    + ",\"code\":" + q(code) + "}";
        } catch (Throwable t) {
            Log2.add("处理推送异常 " + t);
            return "{\"ok\":false,\"err\":\"" + Json.esc(String.valueOf(t)) + "\"}";
        }
    }

    private static String installed(boolean b) {
        return b ? "（已入库）" : "（未入库）";
    }

    public static void copyToClipboard(Context c, String text) {
        try {
            ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("sms", text));
        } catch (Throwable ignored) { }
    }

    // ---------------- 工具 ----------------

    private static String q(String s) {
        return s == null ? "null" : "\"" + Json.esc(s) + "\"";
    }

    private static long num(String query, String key, long def) {
        String v = str(query, key);
        if (v == null) return def;
        try { return Long.parseLong(v.trim()); } catch (Exception e) { return def; }
    }

    private static String str(String query, String key) {
        if (query == null) return null;
        for (String kv : query.split("&")) {
            int i = kv.indexOf('=');
            if (i <= 0) continue;
            if (kv.substring(0, i).equals(key)) {
                try {
                    return java.net.URLDecoder.decode(kv.substring(i + 1), "UTF-8");
                } catch (Exception e) {
                    return kv.substring(i + 1);
                }
            }
        }
        return null;
    }

    private void acquireWifiLock() {
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm == null) return;
            int mode = Build.VERSION.SDK_INT >= 12
                    ? WifiManager.WIFI_MODE_FULL_HIGH_PERF : WifiManager.WIFI_MODE_FULL;
            wifiLock = wm.createWifiLock(mode, "smsbridge");
            wifiLock.setReferenceCounted(false);
            wifiLock.acquire();
        } catch (Throwable ignored) { }
        // 熄屏后 CPU/WiFi 会被挂起，导致接口连不上；常驻一个局部唤醒锁顶住
        try {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                wakeLock = pm.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "smsbridge:cpu");
                wakeLock.setReferenceCounted(false);
                wakeLock.acquire();
            }
        } catch (Throwable ignored) { }
    }

    private void releaseWakeLock() {
        try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); } catch (Throwable ignored) { }
        wakeLock = null;
    }

    private void startForegroundCompat() {
        Notification n;
        if (Build.VERSION.SDK_INT >= 26) {
            n = new Notification.Builder(this, Notifier.CH_SVC)
                    .setContentTitle("短信同步·接收端运行中")
                    .setContentText("端口 " + Store.port(this) + "，等待转发")
                    .setSmallIcon(R.drawable.ic_launcher)
                    .setOngoing(true)
                    .build();
        } else {
            n = new Notification.Builder(this)
                    .setContentTitle("短信同步·接收端运行中")
                    .setContentText("端口 " + Store.port(this))
                    .setSmallIcon(R.drawable.ic_launcher)
                    .setOngoing(true)
                    .build();
        }
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    @Override
    public void onDestroy() {
        startRetry = false;
        RUNNING = false;
        if (server != null) server.stop();
        if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
        releaseWakeLock();
        try {
            com.yd.smssync.common.Discovery.stopResponder();
        } catch (Throwable ignored) { }
        Log2.add("接收服务已停止");
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}