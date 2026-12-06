package com.yd.smssync.sender;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import com.yd.smssync.common.Crypto;
import com.yd.smssync.common.Json;
import com.yd.smssync.common.Log2;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

public class SenderService extends Service {

    public static volatile boolean RUNNING = false;
    private static final int NOTIF_ID = 1001;
    public static final int DEFAULT_PORT = 8765;

    private Thread worker;
    private volatile boolean stop = false;

    @Override
    public void onCreate() {
        super.onCreate();
        RUNNING = true;
        startForegroundCompat();
        try {
            SmsWatcher.start(this);
        } catch (Throwable ignored) { }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (worker == null || !worker.isAlive()) {
            stop = false;
            worker = new Thread(this::loop, "push-loop");
            worker.setDaemon(true);
            worker.start();
        }
        return START_STICKY;
    }

    private void loop() {
        while (!stop) {
            try {
                SmsWatcher.scan(this);
                flush(this);
            } catch (Throwable t) {
                Log2.add("同步异常 " + t);
            }
            try {
                Thread.sleep(10000);
            } catch (InterruptedException e) {
                break;
            }
        }
    }

    /** 把队列里的短信推给所有接收端，全部成功才出队 */
    public static void flush(Context ctx) {
        List<Prefs.Item> list = Prefs.pending(ctx);
        if (list.isEmpty()) return;

        String secret = Prefs.secret(ctx);
        List<String> targets = parseTargets(Prefs.targets(ctx));
        if (targets.isEmpty()) {
            Log2.add("还没填接收端地址");
            return;
        }

        for (Prefs.Item it : list) {
            String payload = buildPayload(it, secret);
            boolean allOk = true;
            for (String t : targets) {
                try {
                    String resp = post(t, payload);
                    if (resp == null || !resp.contains("\"ok\":true")) {
                        allOk = false;
                        Log2.add("推送未确认 " + t + " → " + (resp == null ? "无响应" : resp));
                    }
                } catch (Throwable e) {
                    allOk = false;
                    Log2.add("推送失败 " + t + " → " + e.getClass().getSimpleName());
                }
            }
            if (allOk) {
                Prefs.removePending(ctx, it.id);
                Log2.add("已同步 ✓ " + it.addr);
            } else {
                it.tries++;
                if (it.tries > 3000) {
                    Prefs.removePending(ctx, it.id);
                    Log2.add("放弃推送（重试超限）" + it.addr);
                } else {
                    List<Prefs.Item> cur = Prefs.pending(ctx);
                    for (Prefs.Item x : cur) if (x.id.equals(it.id)) x.tries = it.tries;
                    Prefs.savePending(ctx, cur);
                }
            }
        }
    }

    public static List<String> parseTargets(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null) return out;
        for (String s : raw.split("[,，;；\\s]+")) {
            s = s.trim();
            if (s.isEmpty()) continue;
            s = s.replace("http://", "").replace("https://", "");
            while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
            if (s.isEmpty()) continue;
            if (!s.contains(":")) s = s + ":" + DEFAULT_PORT;
            if (!out.contains(s)) out.add(s);
        }
        return out;
    }

    public static String buildPayload(Prefs.Item it, String secret) {
        StringBuilder sb = new StringBuilder("{");
        sb.append("\"id\":\"").append(Json.esc(it.id)).append("\",");
        sb.append("\"addr\":\"").append(Json.esc(it.addr)).append("\",");
        sb.append("\"ts\":").append(it.ts);
        if (secret == null || secret.isEmpty()) {
            sb.append(",\"body\":\"").append(Json.esc(it.body)).append("\"");
        } else {
            try {
                String[] e = Crypto.encrypt(secret, it.body);
                sb.append(",\"iv\":\"").append(e[0]).append("\"");
                sb.append(",\"ct\":\"").append(e[1]).append("\"");
                sb.append(",\"sig\":\"").append(e[2]).append("\"");
            } catch (Exception ex) {
                sb.append(",\"body\":\"").append(Json.esc(it.body)).append("\"");
            }
        }
        sb.append("}");
        return sb.toString();
    }

    public static String post(String hostPort, String json) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL("http://" + hostPort + "/api/push").openConnection();
        try {
            c.setConnectTimeout(4000);
            c.setReadTimeout(6000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setRequestProperty("Connection", "close");
            byte[] data = json.getBytes("UTF-8");
            c.setFixedLengthStreamingMode(data.length);
            OutputStream os = c.getOutputStream();
            os.write(data);
            os.flush();
            os.close();

            int code = c.getResponseCode();
            InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
            if (is == null) return null;
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            int n;
            while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
            is.close();
            return bo.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }

    private void startForegroundCompat() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel("svc", "后台服务", NotificationManager.IMPORTANCE_MIN);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        Notification n;
        if (Build.VERSION.SDK_INT >= 26) {
            n = new Notification.Builder(this, "svc")
                    .setContentTitle("短信同步已开启")
                    .setContentText("正在监听并转发短信")
                    .setSmallIcon(R.drawable.ic_launcher)
                    .setOngoing(true)
                    .build();
        } else {
            n = new Notification.Builder(this)
                    .setContentTitle("短信同步已开启")
                    .setContentText("正在监听并转发短信")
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
        stop = true;
        RUNNING = false;
        Log2.add("发送服务已停止");
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}