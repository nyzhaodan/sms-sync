package com.yd.smssync.sender;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Telephony;
import android.telephony.SmsMessage;

import com.yd.smssync.common.Crypto;
import com.yd.smssync.common.Log2;
import com.yd.smssync.common.OTP;

import java.util.LinkedHashMap;
import java.util.Map;

/** 监听本机收到的短信（不需要当默认短信应用，有 RECEIVE_SMS 权限即可）。 */
public class SmsReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;
        try {
            SmsMessage[] msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent);
            if (msgs == null || msgs.length == 0) return;

            // 长短信会拆成多条，按发件人合并
            LinkedHashMap<String, StringBuilder> bodies = new LinkedHashMap<>();
            LinkedHashMap<String, Long> times = new LinkedHashMap<>();

            for (SmsMessage m : msgs) {
                if (m == null) continue;
                String addr = m.getOriginatingAddress();
                if (addr == null) addr = "未知号码";
                StringBuilder sb = bodies.get(addr);
                if (sb == null) {
                    sb = new StringBuilder();
                    bodies.put(addr, sb);
                    times.put(addr, m.getTimestampMillis());
                }
                String b = m.getMessageBody();
                if (b != null) sb.append(b);
            }

            boolean got = false;
            for (Map.Entry<String, StringBuilder> e : bodies.entrySet()) {
                String addr = e.getKey();
                String body = e.getValue().toString().trim();
                if (body.isEmpty()) continue;
                if (Prefs.filter(ctx) && !OTP.isOtp(body)) {
                    Log2.add("跳过非验证码短信 " + addr);
                    continue;
                }
                Prefs.Item it = new Prefs.Item();
                Long t = times.get(addr);
                it.ts = t != null ? t : System.currentTimeMillis();
                it.id = Crypto.md5(addr + "|" + it.ts + "|" + body);
                it.addr = addr;
                it.body = body;
                Prefs.addPending(ctx, it);
                Log2.add("捕获短信 " + addr + " 长度" + body.length());
                got = true;
            }

            if (got) {
                // Android 12+ 后台不允许启动前台服务，失败也没关系：服务在跑的话循环会自动发出
                try {
                    Intent svc = new Intent(ctx, SenderService.class).setAction("flush");
                    if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(svc);
                    else ctx.startService(svc);
                } catch (Throwable ignored) { }
            }
        } catch (Throwable t) {
            Log2.add("解析短信失败: " + t);
        }
    }
}