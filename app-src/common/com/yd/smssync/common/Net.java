package com.yd.smssync.common;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 取本机局域网 IPv4。 */
public class Net {

    /** 优先返回 wlan 的站点本地地址 */
    public static String ip() {
        List<String> all = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    InetAddress a = ia.getAddress();
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) {
                        String ip = a.getHostAddress();
                        if (ni.getName().startsWith("wlan") || ni.getName().startsWith("ap")
                                || ni.getName().startsWith("eth")) {
                            return ip;
                        }
                        all.add(ip);
                    }
                }
            }
        } catch (Exception ignored) { }
        return all.isEmpty() ? "未知" : all.get(0);
    }
}