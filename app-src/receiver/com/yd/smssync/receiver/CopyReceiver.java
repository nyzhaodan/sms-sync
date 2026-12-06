package com.yd.smssync.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

public class CopyReceiver extends BroadcastReceiver {

    public static final String ACTION_COPY = "com.yd.smssync.receiver.COPY";

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (intent == null) return;
        String text = intent.getStringExtra("text");
        if (text == null) return;
        PushService.copyToClipboard(ctx, text);
        Toast.makeText(ctx, "已复制：" + text, Toast.LENGTH_SHORT).show();
    }
}