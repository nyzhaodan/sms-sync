package com.yd.smssync.receiver;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;

/** 占位：系统"快速回复"用。成为默认短信应用必须具备此组件。 */
public class HeadlessSmsSendService extends Service {
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_NOT_STICKY;
    }
}