package com.yd.smssync.receiver;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.provider.Telephony;

import com.yd.smssync.common.Log2;

/** 往系统短信库写一条"收件箱"记录。只有默认短信应用才写得进去。 */
public class InboxWriter {

    public static boolean isDefaultSms(Context c) {
        try {
            String pkg = Telephony.Sms.getDefaultSmsPackage(c);
            return c.getPackageName().equals(pkg);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean insert(Context c, String addr, String body, long ts) {
        if (!isDefaultSms(c)) {
            Log2.add("未设为默认短信应用，本条只弹通知未入库");
            return false;
        }

        // 无 SIM 卡时 sub_id 只能是 -1；个别 ROM 校验严格，逐个回落
        int[] subs = {-1, 0, Integer.MIN_VALUE};
        for (int sub : subs) {
            ContentValues v = base(addr, body, ts);
            if (sub != Integer.MIN_VALUE) v.put("sub_id", sub);
            try {
                Uri u = c.getContentResolver().insert(Uri.parse("content://sms/inbox"), v);
                if (u != null) return true;
            } catch (Throwable t) {
                // 换下一个 sub_id 再试
            }
        }
        Log2.add("写入短信库失败（可换 sub_id 或检查短信权限）");
        return false;
    }

    private static ContentValues base(String addr, String body, long ts) {
        ContentValues v = new ContentValues();
        v.put("address", addr == null ? "未知号码" : addr);
        v.put("body", body);
        v.put("date", ts);
        v.put("date_sent", ts);
        v.put("read", 0);
        v.put("seen", 0);
        v.put("type", 1);
        v.put("protocol", 0);
        return v;
    }
}