package com.yd.smssync.common;

import android.content.Context;
import android.net.DhcpInfo;
import android.net.wifi.WifiManager;
import android.os.Build;

import org.json.JSONObject;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 局域网自动发现：UDP 8777 广播探测，对端回自己的角色和端口。
 * 探测包: "SMSSYNC?1"
 * 回复包: {"app":"smssync","role":"receiver","name":"ELS-AN00","http":8765}
 */
public class Discovery {

    public static final int PORT = 8777;
    private static final String PROBE = "SMSSYNC?1";
    private static final String APP = "smssync";

    public static class Peer {
        public String ip = "";
        public String role = "";
        public String name = "";
        public int http = 0;

        public String label() {
            String n = name == null || name.isEmpty() ? "未知设备" : name;
            return n + "　" + ip + (http > 0 ? ":" + http : "");
        }
    }

    private static DatagramSocket responder;
    private static Thread responderThread;

    /** 启动应答器：别人扫我时回话 */
    public static synchronized void startResponder(final String role, final int httpPort) {
        if (responderThread != null && responderThread.isAlive()) return;
        responderThread = new Thread(() -> {
            try {
                DatagramSocket s = new DatagramSocket(PORT);
                s.setBroadcast(true);
                s.setSoTimeout(3000);
                responder = s;
                byte[] buf = new byte[512];
                while (!s.isClosed()) {
                    DatagramPacket p = new DatagramPacket(buf, buf.length);
                    try {
                        s.receive(p);
                    } catch (SocketTimeoutException te) {
                        continue;
                    } catch (Throwable t) {
                        break;
                    }
                    String msg = new String(p.getData(), 0, p.getLength(), "UTF-8").trim();
                    if (!PROBE.equals(msg)) continue;
                    try {
                        JSONObject o = new JSONObject();
                        o.put("app", APP);
                        o.put("role", role);
                        o.put("name", Build.MODEL == null ? "Android" : Build.MODEL);
                        o.put("http", httpPort);
                        byte[] out = o.toString().getBytes("UTF-8");
                        s.send(new DatagramPacket(out, out.length, p.getAddress(), p.getPort()));
                    } catch (Throwable ignored) { }
                }
            } catch (Throwable ignored) { }
        }, "discovery-responder");
        responderThread.setDaemon(true);
        responderThread.start();
    }

    public static synchronized void stopResponder() {
        try {
            if (responder != null) responder.close();
        } catch (Throwable ignored) { }
        responder = null;
        responderThread = null;
    }

    /** 广播探测，收集 timeoutMs 内回复的对端（去重）。阻塞调用，别放主线程。 */
    public static List<Peer> scan(Context ctx, int timeoutMs) {
        List<Peer> out = new ArrayList<>();
        Map<String, Peer> seen = new LinkedHashMap<>();
        DatagramSocket s = null;
        try {
            s = new DatagramSocket();
            s.setBroadcast(true);
            s.setSoTimeout(300);
            byte[] data = PROBE.getBytes("UTF-8");
            List<InetAddress> targets = new ArrayList<>();
            targets.add(InetAddress.getByName("255.255.255.255"));
            InetAddress b = subnetBroadcast(ctx);
            if (b != null && !targets.contains(b)) targets.add(b);
            for (InetAddress a : targets) {
                try {
                    s.send(new DatagramPacket(data, data.length, a, PORT));
                } catch (Throwable ignored) { }
            }
            long end = System.currentTimeMillis() + timeoutMs;
            byte[] buf = new byte[1024];
            while (System.currentTimeMillis() < end) {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                try {
                    s.receive(p);
                } catch (SocketTimeoutException te) {
                    continue;
                } catch (Throwable t) {
                    break;
                }
                String ip = p.getAddress().getHostAddress();
                if (ip.equals(Net.ip())) continue;   // 别把自己算进去
                String msg = new String(p.getData(), 0, p.getLength(), "UTF-8").trim();
                if (!msg.startsWith("{")) continue;
                try {
                    JSONObject o = new JSONObject(msg);
                    if (!APP.equals(o.optString("app"))) continue;
                    Peer peer = new Peer();
                    peer.ip = ip;
                    peer.role = o.optString("role", "");
                    peer.name = o.optString("name", "");
                    peer.http = o.optInt("http", 0);
                    seen.put(ip + "|" + peer.role, peer);
                } catch (Throwable ignored) { }
            }
        } catch (Throwable ignored) {
        } finally {
            try { if (s != null) s.close(); } catch (Throwable ignored) { }
        }
        out.addAll(seen.values());
        return out;
    }

    /** 按本机 IP + 掩码算出的网段广播地址，部分路由器不放行 255.255.255.255 */
    private static InetAddress subnetBroadcast(Context ctx) {
        try {
            WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm == null) return null;
            DhcpInfo d = wm.getDhcpInfo();
            if (d == null || d.ipAddress == 0 || d.netmask == 0) return null;
            int bcast = (d.ipAddress & d.netmask) | ~d.netmask;
            byte[] q = new byte[]{
                    (byte) (bcast & 0xff),
                    (byte) ((bcast >> 8) & 0xff),
                    (byte) ((bcast >> 16) & 0xff),
                    (byte) ((bcast >> 24) & 0xff)
            };
            return InetAddress.getByAddress(q);
        } catch (Throwable t) {
            return null;
        }
    }
}