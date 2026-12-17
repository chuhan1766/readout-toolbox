package com.readout.toolbox;

import java.net.InetSocketAddress;
import java.net.Socket;

/** 网络相关的小工具 */
public final class Net {

    /** 最近一次测速失败的原因，方便界面显示 */
    public static volatile String lastError = "";

    private Net() {
    }

    /**
     * 用 TCP 三次握手测延迟。
     * 安卓上 InetAddress.isReachable() 走 ICMP，绝大多数机型没权限，必然超时，
     * 所以改成连服务器端口：能连上就说明通路正常，握手耗时就是延迟。
     *
     * @return 毫秒；-1 表示超时或失败
     */
    public static long tcpPing(String host, int port, int timeoutMs) {
        Socket socket = new Socket();
        long start = System.currentTimeMillis();
        try {
            socket.connect(new InetSocketAddress(host, port), timeoutMs);
            return System.currentTimeMillis() - start;
        } catch (Exception e) {
            String msg = e.getMessage();
            lastError = e.getClass().getSimpleName() + (msg == null ? "" : "：" + msg);
            return -1;
        } finally {
            try {
                socket.close();
            } catch (Exception ignored) {
            }
        }
    }

    /** 主目标（阿里 DNS 的 443，国内基本都能通） */
    public static long ping() {
        long ms = tcpPing("223.5.5.5", 443, 2000);
        if (ms < 0) {
            ms = tcpPing("www.baidu.com", 443, 2500);
        }
        return ms;
    }

    /** WiFi 名称是否可用（安卓 8.1 起没定位权限会返回 <unknown ssid> 或 0x 开头） */
    public static boolean isSsidReadable(String ssid) {
        if (ssid == null) {
            return false;
        }
        String s = ssid.trim();
        if (s.isEmpty()) {
            return false;
        }
        if ("<unknown ssid>".equals(s)) {
            return false;
        }
        return !s.startsWith("0x");
    }

    public static String cleanSsid(String ssid) {
        return ssid == null ? "" : ssid.replace("\"", "");
    }
}