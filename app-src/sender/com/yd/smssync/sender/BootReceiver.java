package com.yd.smssync.sender;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (!Prefs.boot(ctx) || !Prefs.enabled(ctx)) return;
        Intent svc = new Intent(ctx, SenderService.class).setAction("boot");
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(svc);
        else ctx.startService(svc);
    }
}