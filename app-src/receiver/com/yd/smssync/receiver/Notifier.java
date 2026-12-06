package com.yd.smssync.receiver;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;

/** 用"短信样式"的通知把消息弹出来。 */
public class Notifier {

    public static final String CH_SMS = "sms_in";
    public static final String CH_SVC = "svc";

    public static void ensureChannels(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);

        NotificationChannel sms = new NotificationChannel(CH_SMS, "短信", NotificationManager.IMPORTANCE_HIGH);
        sms.setDescription("转发过来的短信");
        sms.enableVibration(true);
        sms.setShowBadge(true);
        sms.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build());
        nm.createNotificationChannel(sms);

        NotificationChannel svc = new NotificationChannel(CH_SVC, "后台服务", NotificationManager.IMPORTANCE_MIN);
        svc.setShowBadge(false);
        nm.createNotificationChannel(svc);
    }

    public static void show(Context c, String id, String addr, String body, String code, boolean inserted) {
        ensureChannels(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);

        Intent open = new Intent(c, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String copyText = (code != null && !code.isEmpty()) ? code : body;
        Intent cp = new Intent(c, CopyReceiver.class)
                .setAction(CopyReceiver.ACTION_COPY)
                .putExtra("text", copyText);
        PendingIntent cpPi = PendingIntent.getBroadcast(c, Math.abs(id.hashCode()), cp,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title = (addr == null || addr.isEmpty()) ? "新短信" : addr;

        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(c, CH_SMS);
        else b = new Notification.Builder(c);

        b.setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setPriority(Notification.PRIORITY_HIGH)
                .setWhen(System.currentTimeMillis())
                .setShowWhen(true)
                .setDefaults(Notification.DEFAULT_ALL)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(0, code != null && !code.isEmpty() ? ("复制 " + code) : "复制内容", cpPi);

        nm.notify("sms_" + id, Math.abs(id.hashCode()), b.build());
    }
}