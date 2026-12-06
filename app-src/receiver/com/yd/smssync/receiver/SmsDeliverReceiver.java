package com.yd.smssync.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

import com.yd.smssync.common.Crypto;
import com.yd.smssync.common.Log2;
import com.yd.smssync.common.OTP;

/** 成为默认短信应用后，真短信从这里进来，必须由我们写库并弹通知，否则短信会"消失"。 */
public class SmsDeliverReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (!Telephony.Sms.Intents.SMS_DELIVER_ACTION.equals(action)) return;

        try {
            SmsMessage[] msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent);
            if (msgs == null || msgs.length == 0) return;

            StringBuilder sbAll = new StringBuilder();
            String addr = null;
            long ts = System.currentTimeMillis();

            for (SmsMessage m : msgs) {
                if (m == null) continue;
                if (addr == null) addr = m.getOriginatingAddress();
                ts = m.getTimestampMillis();
                if (m.getMessageBody() != null) sbAll.append(m.getMessageBody());
            }
            if (addr == null) addr = "未知号码";
            String body = sbAll.toString().trim();
            if (body.isEmpty()) return;

            InboxWriter.insert(ctx, addr, body, ts);
            String code = OTP.extract(body);
            String id = Crypto.md5(addr + "|" + ts + "|" + body);
            Notifier.show(ctx, id, addr, body, code, true);

            Store.Msg m = new Store.Msg();
            m.id = id;
            m.addr = addr;
            m.body = body;
            m.code = code;
            m.ts = ts;
            m.local = true;
            m.inserted = true;
            Store.addRecent(ctx, m);

            Log2.add("本机收到短信 " + addr + (code != null ? " 验证码 " + code : ""));
        } catch (Throwable t) {
            Log2.add("本机短信处理异常 " + t);
        }
    }
}