package com.yd.smssync.sender;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
import com.yd.smssync.common.Log2;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private TextView tvStatus, tvPeer, tvQueue, tvLog, tvEmpty, tvAdv;
    private View dot;
    private LinearLayout cardPeers, llPeers, llAdv;
    private EditText etTarget, etSecret;
    private CheckBox cbFilter, cbBoot;
    private Button btnScan;
    private ScrollView sv;

    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean scanning = false;
    private boolean isPaused = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);

        sv = findViewById(R.id.sv);
        dot = findViewById(R.id.dot);
        tvStatus = findViewById(R.id.tvStatus);
        tvPeer = findViewById(R.id.tvPeer);
        tvQueue = findViewById(R.id.tvQueue);
        tvLog = findViewById(R.id.tvLog);
        tvEmpty = findViewById(R.id.tvEmpty);
        tvAdv = findViewById(R.id.tvAdv);
        cardPeers = findViewById(R.id.cardPeers);
        llPeers = findViewById(R.id.llPeers);
        llAdv = findViewById(R.id.llAdv);
        etTarget = findViewById(R.id.etTarget);
        etSecret = findViewById(R.id.etSecret);
        cbFilter = findViewById(R.id.cbFilter);
        cbBoot = findViewById(R.id.cbBoot);
        btnScan = findViewById(R.id.btnScan);

        etTarget.setText(Prefs.targets(this));
        etSecret.setText(Prefs.secret(this));
        cbFilter.setChecked(Prefs.filter(this));
        cbBoot.setChecked(Prefs.boot(this));

        btnScan.setOnClickListener(v -> startScan());
        findViewById(R.id.btnTest).setOnClickListener(v -> testPush());
        findViewById(R.id.tvAbout).setOnClickListener(v -> About.show(this, "sender"));

        findViewById(R.id.btnStart).setOnClickListener(v -> startService());
        findViewById(R.id.btnStop).setOnClickListener(v -> stopService());

        tvAdv.setOnClickListener(v -> {
            boolean show = llAdv.getVisibility() != View.VISIBLE;
            llAdv.setVisibility(show ? View.VISIBLE : View.GONE);
            tvAdv.setText(show ? "收起设置" : "展开设置");
        });

        Discovery.startResponder("sender", 0);
        askPermission();
        if (Prefs.enabled(this) && !SenderService.RUNNING) startService();

        if (Prefs.targets(this).isEmpty()) {
            h.postDelayed(this::startScan, 700);
        }
    }

    // ---------------- 局域网发现 ----------------

    private void startScan() {
        if (scanning) return;
        scanning = true;
        btnScan.setEnabled(false);
        btnScan.setText("正在扫描…");
        tvEmpty.setVisibility(View.GONE);
        llPeers.removeAllViews();
        cardPeers.setVisibility(View.GONE);

        new Thread(() -> {
            final List<Discovery.Peer> all = Discovery.scan(getApplicationContext(), 3500);
            final List<Discovery.Peer> receivers = new ArrayList<>();
            for (Discovery.Peer p : all) {
                if ("receiver".equals(p.role)) receivers.add(p);
            }
            runOnUiThread(() -> {
                scanning = false;
                btnScan.setEnabled(true);
                btnScan.setText("扫描局域网");
                if (receivers.isEmpty()) {
                    tvEmpty.setText(all.isEmpty()
                            ? "没扫到设备。确认接收端手机开着 App 并连着同一个 WiFi"
                            : "扫到了设备，但对方不是接收端或没开服务");
                    tvEmpty.setVisibility(View.VISIBLE);
                } else {
                    showPeers(receivers, "点一下就连上");
                }
            });
        }, "lan-scan").start();
    }

    private void showPeers(List<Discovery.Peer> peers, String hint) {
        if (peers.isEmpty()) return;
        cardPeers.setVisibility(View.VISIBLE);
        tvEmpty.setVisibility(View.GONE);
        llPeers.removeAllViews();

        for (Discovery.Peer p : peers) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_peer);
            int pad = dp(14);
            row.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = dp(8);
            row.setLayoutParams(rlp);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView name = new TextView(this);
            name.setText(p.name == null || p.name.isEmpty() ? "接收端" : p.name);
            name.setTextSize(15);
            name.setTextColor(0xFF131A22);
            name.setTypeface(Typeface.DEFAULT_BOLD);

            TextView sub = new TextView(this);
            sub.setText(p.ip + (p.http > 0 ? ":" + p.http : "") + "　接收端");
            sub.setTextSize(12);
            sub.setTextColor(0xFF6B7684);
            sub.setPadding(0, dp(3), 0, 0);

            col.addView(name);
            col.addView(sub);

            TextView go = new TextView(this);
            go.setText("连接 ›");
            go.setTextSize(14);
            go.setTextColor(0xFF0F7A37);
            go.setPadding(dp(8), dp(6), 0, dp(6));

            row.addView(col);
            row.addView(go);
            row.setOnClickListener(v -> connect(p));
            llPeers.addView(row);
        }
    }

    private void connect(Discovery.Peer p) {
        String target = p.ip + ":" + (p.http > 0 ? p.http : 8765);
        Prefs.setTargets(this, target);
        Prefs.setPeerName(this, p.name == null ? "" : p.name);
        etTarget.setText(target);
        saveConfig();
        startService();
        Toast.makeText(this, "已连接 " + (p.name == null || p.name.isEmpty() ? target : p.name),
                Toast.LENGTH_SHORT).show();
        cardPeers.setVisibility(View.GONE);
    }

    // ---------------- 服务 ----------------

    private void saveConfig() {
        String t = etTarget.getText().toString().trim();
        if (!t.isEmpty()) Prefs.setTargets(this, t);
        Prefs.setSecret(this, etSecret.getText().toString().trim());
        Prefs.setFilter(this, cbFilter.isChecked());
        Prefs.setBoot(this, cbBoot.isChecked());
    }

    private void startService() {
        saveConfig();
        Prefs.setEnabled(this, true);
        Intent i = new Intent(this, SenderService.class).setAction("start");
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
        else startService(i);
        Log2.add("发送服务启动");
        try {
            SmsWatcher.start(this);
            SmsWatcher.scan(this);
        } catch (Throwable ignored) { }
    }

    private void stopService() {
        saveConfig();
        Prefs.setEnabled(this, false);
        stopService(new Intent(this, SenderService.class));
    }

    private void testPush() {
        saveConfig();
        Prefs.Item it = new Prefs.Item();
        it.addr = "自检测试";
        it.ts = System.currentTimeMillis();
        it.body = "【短信同步】验证码 123456，这是发送端自检消息，收到即链路正常。";
        it.id = Crypto.md5(it.addr + it.ts + it.body);
        Prefs.addPending(this, it);
        Log2.add("已加入一条测试消息");
        startService();
    }

    // ---------------- 状态刷新 ----------------

    private void tick() {
        final int svY = sv == null ? 0 : sv.getScrollY();
        String target = Prefs.targets(this);
        boolean running = SenderService.RUNNING;

        if (target == null || target.trim().isEmpty()) {
            dot.setBackgroundResource(R.drawable.dot_off);
            tvStatus.setText("未连接接收端");
            tvPeer.setText("点上面的「扫描局域网」找到接收端，扫到点一下就行");
        } else if (running) {
            dot.setBackgroundResource(R.drawable.dot_on);
            String name = Prefs.peerName(this);
            if (name == null || name.isEmpty()) name = target;
            tvStatus.setText("已连接 " + name);
            tvPeer.setText("转发到 " + target);
        } else {
            dot.setBackgroundResource(R.drawable.dot_off);
            tvStatus.setText("服务未启动");
            tvPeer.setText("接收端 " + target + "，点「启动服务」开始转发");
        }

        String q = "待发队列 " + Prefs.pending(this).size() + " 条";
        if (!q.equals(tvQueue.getText().toString())) tvQueue.setText(q);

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
        tick();
    }

    @Override
    protected void onPause() {
        super.onPause();
        isPaused = true;
        h.removeCallbacksAndMessages(null);
        saveConfig();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void askPermission() {
        List<String> need = new ArrayList<>();
        String[] ps = {Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS};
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