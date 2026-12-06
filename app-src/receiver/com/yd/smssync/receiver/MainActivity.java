package com.yd.smssync.receiver;

import android.Manifest;
import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.provider.Telephony;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.yd.smssync.common.About;
import com.yd.smssync.common.Crypto;
import com.yd.smssync.common.Discovery;
import com.yd.smssync.common.Json;
import com.yd.smssync.common.Log2;
import com.yd.smssync.common.Net;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private View dot;
    private TextView tvService, tvAddr, tvDefault, tvCode, tvMsgs, tvLog, tvSenderEmpty, tvAdv;
    private LinearLayout llSenders, llAdv;
    private EditText etSecret, etPort;
    private CheckBox cbAutoCopy;

    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean isPaused = false;
    private boolean scanning = false;
    private String lastCode = "";
    private ScrollView sv;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);

        sv = findViewById(R.id.sv);
        dot = findViewById(R.id.dot);
        tvService = findViewById(R.id.tvService);
        tvAddr = findViewById(R.id.tvAddr);
        tvDefault = findViewById(R.id.tvDefault);
        tvCode = findViewById(R.id.tvCode);
        tvMsgs = findViewById(R.id.tvMsgs);
        tvLog = findViewById(R.id.tvLog);
        tvSenderEmpty = findViewById(R.id.tvSenderEmpty);
        tvAdv = findViewById(R.id.tvAdv);
        llSenders = findViewById(R.id.llSenders);
        llAdv = findViewById(R.id.llAdv);
        etSecret = findViewById(R.id.etSecret);
        etPort = findViewById(R.id.etPort);
        cbAutoCopy = findViewById(R.id.cbAutoCopy);

        etSecret.setText(Store.secret(this));
        etPort.setText(String.valueOf(Store.port(this)));
        cbAutoCopy.setChecked(Store.autoCopy(this));

        findViewById(R.id.tvAbout).setOnClickListener(v -> About.show(this, "receiver"));

        findViewById(R.id.btnStart).setOnClickListener(v -> startSvc());
        findViewById(R.id.btnStop).setOnClickListener(v -> stopSvc());
        findViewById(R.id.btnCopy).setOnClickListener(v -> copyCode());
        findViewById(R.id.btnSelfTest).setOnClickListener(v -> selfTest());
        findViewById(R.id.btnRole).setOnClickListener(v -> requestRole());
        findViewById(R.id.btnBattery).setOnClickListener(v -> requestBattery());
        findViewById(R.id.btnScanSender).setOnClickListener(v -> scanSenders());

        tvAdv.setOnClickListener(v -> {
            boolean show = llAdv.getVisibility() != View.VISIBLE;
            llAdv.setVisibility(show ? View.VISIBLE : View.GONE);
            tvAdv.setText(show ? "收起设置" : "展开设置");
        });

        askPermission();
        if (Store.enabled(this) && !PushService.RUNNING) startSvc();

        h.postDelayed(this::scanSenders, 1200);
    }

    // ---------------- 发现发送端 ----------------

    private void scanSenders() {
        if (scanning) return;
        scanning = true;
        new Thread(() -> {
            final List<Discovery.Peer> all = Discovery.scan(getApplicationContext(), 3000);
            final List<Discovery.Peer> senders = new ArrayList<>();
            for (Discovery.Peer p : all) {
                if ("sender".equals(p.role)) senders.add(p);
            }
            runOnUiThread(() -> {
                scanning = false;
                llSenders.removeAllViews();
                tvSenderEmpty.setVisibility(senders.isEmpty() ? View.VISIBLE : View.GONE);
                for (Discovery.Peer p : senders) {
                    TextView tv = new TextView(this);
                    tv.setText((p.name == null || p.name.isEmpty() ? "发送端" : p.name) + "　" + p.ip);
                    tv.setTextSize(14);
                    tv.setTextColor(0xFF131A22);
                    tv.setBackgroundResource(R.drawable.bg_peer);
                    int pad = dp(12);
                    tv.setPadding(pad, pad, pad, pad);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    lp.topMargin = dp(6);
                    tv.setLayoutParams(lp);
                    llSenders.addView(tv);
                }
            });
        }, "scan-senders").start();
    }

    // ---------------- 服务 ----------------

    private void save() {
        Store.setSecret(this, etSecret.getText().toString().trim());
        try {
            int pt = Integer.parseInt(etPort.getText().toString().trim());
            if (pt >= 1024 && pt <= 65535) Store.setPort(this, pt);
        } catch (Exception ignored) { }
        Store.setAutoCopy(this, cbAutoCopy.isChecked());
    }

    private void startSvc() {
        save();
        Store.setEnabled(this, true);
        Intent i = new Intent(this, PushService.class).setAction("start");
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
        else startService(i);
        Log2.add("接收服务启动");
        Toast.makeText(this, "服务已启动", Toast.LENGTH_SHORT).show();
    }

    private void stopSvc() {
        save();
        Store.setEnabled(this, false);
        stopService(new Intent(this, PushService.class));
        Toast.makeText(this, "服务已停止", Toast.LENGTH_SHORT).show();
    }

    private void copyCode() {
        Store.Msg m = Store.latest(this, 24L * 3600 * 1000, null);
        if (m == null) {
            Toast.makeText(this, "最近没有验证码", Toast.LENGTH_SHORT).show();
        } else {
            PushService.copyToClipboard(this, m.code);
            Toast.makeText(this, "已复制 " + m.code, Toast.LENGTH_SHORT).show();
        }
    }

    private void selfTest() {
        save();
        String addr = "自检";
        long ts = System.currentTimeMillis();
        String body = "【短信同步】验证码 246810，这是接收端自检消息。";
        StringBuilder sb = new StringBuilder("{");
        sb.append("\"id\":\"").append(Crypto.md5(addr + ts + body)).append("\",");
        sb.append("\"addr\":\"").append(addr).append("\",");
        sb.append("\"ts\":").append(ts);
        String secret = Store.secret(this);
        if (secret.isEmpty()) {
            sb.append(",\"body\":\"").append(Json.esc(body)).append("\"");
        } else {
            try {
                String[] e = Crypto.encrypt(secret, body);
                sb.append(",\"iv\":\"").append(e[0]).append("\"")
                        .append(",\"ct\":\"").append(e[1]).append("\"")
                        .append(",\"sig\":\"").append(e[2]).append("\"");
            } catch (Exception ex) {
                sb.append(",\"body\":\"").append(Json.esc(body)).append("\"");
            }
        }
        sb.append("}");
        String r = PushService.handlePush(this, sb.toString());
        Log2.add("自检结果 " + r);
        Toast.makeText(this, r, Toast.LENGTH_LONG).show();
    }

    private void requestRole() {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                RoleManager rm = (RoleManager) getSystemService(RoleManager.class);
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_SMS)) {
                    if (rm.isRoleHeld(RoleManager.ROLE_SMS)) {
                        Toast.makeText(this, "已经是默认短信应用", Toast.LENGTH_SHORT).show();
                    } else {
                        startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_SMS), 100);
                    }
                } else {
                    legacyRole();
                }
            } else {
                legacyRole();
            }
        } catch (Throwable t) {
            Toast.makeText(this, "申请失败：" + t, Toast.LENGTH_LONG).show();
        }
    }

    private void legacyRole() {
        Intent i = new Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT);
        i.putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, getPackageName());
        startActivity(i);
    }

    private void requestBattery() {
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            i.setData(Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(this, "请手动到系统设置里关闭电池优化", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 100) {
            Log2.add(resultCode == RESULT_OK ? "已获得默认短信应用角色" : "未获得默认短信角色");
        }
    }

    // ---------------- 状态刷新 ----------------

    private void tick() {
        final int svY = sv == null ? 0 : sv.getScrollY();
        int port = Store.port(this);
        boolean running = PushService.RUNNING;
        boolean def = InboxWriter.isDefaultSms(this);

        dot.setBackgroundResource(running ? R.drawable.dot_on : R.drawable.dot_off);
        tvService.setText(running ? "服务运行中" : "服务未启动");

        String addr = "本机地址　" + Net.ip() + ":" + port;
        if (!addr.equals(tvAddr.getText().toString())) tvAddr.setText(addr);

        String d = def ? "✔ 已是默认短信应用（短信会进系统会话）"
                : "✘ 还不是默认短信应用，点下方「设为默认短信应用」（在高级设置里）";
        if (PushService.LAST_ERROR != null && !PushService.LAST_ERROR.isEmpty()) {
            d = d + "\n" + PushService.LAST_ERROR;
        }
        if (!d.equals(tvDefault.getText().toString())) tvDefault.setText(d);

        Store.Msg latest = Store.latest(this, 24L * 3600 * 1000, null);
        String codeTxt = (latest == null || latest.code == null || latest.code.isEmpty()) ? "—" : latest.code;
        lastCode = latest == null || latest.code == null ? "" : latest.code;
        if (!codeTxt.equals(tvCode.getText().toString())) tvCode.setText(codeTxt);

        List<Store.Msg> list = Store.recent(this);
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (Store.Msg m : list) {
            if (n++ >= 6) break;
            sb.append(m.addr).append(m.local ? " [本机]" : "")
                    .append(m.inserted ? "" : " [未入库]")
                    .append('\n')
                    .append(m.code != null ? "验证码 " + m.code + "  " : "")
                    .append(m.body.length() > 60 ? m.body.substring(0, 60) + "…" : m.body)
                    .append("\n\n");
        }
        String mtxt = sb.length() == 0 ? "（暂无）" : sb.toString().trim();
        if (!mtxt.equals(tvMsgs.getText().toString())) tvMsgs.setText(mtxt);

        String log = Log2.dump();
        if (!log.equals(tvLog.getText().toString())) tvLog.setText(log);

        if (sv != null && sv.getScrollY() != svY) sv.scrollTo(0, svY);
        if (!isPaused) h.postDelayed(this::tick, 1000);
    }

    @Override
    protected void onResume() {
        super.onResume();
        isPaused = false;
        h.removeCallbacksAndMessages(null);
        if (sv != null) sv.post(() -> sv.scrollTo(0, 0));
        tick();
    }

    @Override
    protected void onPause() {
        super.onPause();
        isPaused = true;
        h.removeCallbacksAndMessages(null);
        save();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void askPermission() {
        List<String> need = new ArrayList<>();
        String[] ps = {
                Manifest.permission.RECEIVE_SMS,
                Manifest.permission.READ_SMS,
                Manifest.permission.SEND_SMS
        };
        for (String p : ps) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) need.add(p);
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            need.add("android.permission.POST_NOTIFICATIONS");
        }
        if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), 1);
    }
}