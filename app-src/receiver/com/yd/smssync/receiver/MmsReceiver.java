package com.yd.smssync.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.yd.smssync.common.Log2;

/** 占位：成为默认短信应用后彩信会走这里。本方案不处理彩信，仅记录。 */
public class MmsReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Log2.add("收到彩信推送（本应用不处理彩信）");
    }
}