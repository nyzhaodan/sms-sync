package com.yd.smssync.common;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 关于对话框：版本、发布页、下载页 */
public class About {

    public static final String VERSION = "1.2.0";
    /** 发布页（介绍 / 更新日志 / 下载全在这一个页面） */
    public static final String PAGE = "https://yyys0377.doubao.link/app/app_17kfe5w3qvt";
    /** 下载页（发布页里的下载区） */
    public static final String DOWNLOAD = PAGE + "#download";

    private static int dp(Activity a, int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                a.getResources().getDisplayMetrics());
    }

    private static TextView line(Activity a, String text, int size, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(a, 5), 0, dp(a, 5));
        return t;
    }

    public static void show(final Activity a, String role) {
        String title = "sender".equals(role) ? "短信同步 · 发送端" : "短信同步 · 接收端";

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = dp(a, 20);
        box.setPadding(p, dp(a, 8), p, dp(a, 4));

        box.addView(line(a, title, 17, 0xFF0F172A, true));
        box.addView(line(a, "版本 v" + VERSION, 13, 0xFF2563EB, true));

        TextView desc = line(a,
                "同一 WiFi 下，一端收到短信自动转给另一端；"
                        + "接收端像真收到一样入库、弹通知，并开着 HTTP 接口给 AI 取验证码。全程局域网点对点，不经过服务器。",
                13, 0xFF475569, false);
        desc.setPadding(0, dp(a, 10), 0, dp(a, 8));
        box.addView(desc);

        TextView pub = line(a, "发布页\n" + PAGE, 12, 0xFF0F172A, false);
        pub.setPadding(0, dp(a, 8), 0, dp(a, 6));
        box.addView(pub);

        TextView dl = line(a, "下载页\n" + DOWNLOAD, 12, 0xFF0F172A, false);
        dl.setPadding(0, 0, 0, dp(a, 8));
        box.addView(dl);

        TextView foot = line(a,
                "打开发布页可以看到介绍、更新日志和两个安装包下载按钮。\n"
                        + "用法：发送端点「扫描局域网」→ 点连接；接收端「启动服务」并设为默认短信应用。",
                12, 0xFF64748B, false);
        box.addView(foot);

        new AlertDialog.Builder(a)
                .setTitle("关于")
                .setView(box)
                .setPositiveButton("知道了", null)
                .setNeutralButton("发布页", (d, w) -> open(a, PAGE))
                .setNegativeButton("下载页", (d, w) -> open(a, DOWNLOAD))
                .show();
    }

    private static void open(Activity a, String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            a.startActivity(i);
        } catch (Exception e) {
            android.widget.Toast.makeText(a, "没有可用的浏览器", android.widget.Toast.LENGTH_SHORT).show();
        }
    }
}