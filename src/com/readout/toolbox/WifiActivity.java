package com.readout.toolbox;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 网络诊断：WiFi 信息 + 延迟与丢包测试（TCP 握手测量） */
public class WifiActivity extends Activity {

    private TextView tvSsid, tvRssi, tvLink, tvIp, tvAvg, tvLoss, tvDetail, tvWifiHint;
    private Button btnTest;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean testing = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = Ui.column(this);
        root.addView(Ui.header(this, "网络诊断"));

        LinearLayout infoCard = Ui.card(this);
        tvSsid = Ui.tv(this, "--", 15, Ui.TITLE);
        infoCard.addView(Ui.kvRow(this, "WiFi 名称", tvSsid));
        tvRssi = Ui.tv(this, "--", 15, Ui.TITLE);
        infoCard.addView(Ui.kvRow(this, "信号强度", tvRssi));
        tvLink = Ui.tv(this, "--", 15, Ui.TITLE);
        infoCard.addView(Ui.kvRow(this, "链接速率", tvLink));
        tvIp = Ui.tv(this, "--", 15, Ui.TITLE);
        infoCard.addView(Ui.kvRow(this, "本机 IP", tvIp));

        tvWifiHint = Ui.tv(this, "", 11, Ui.DIM);
        Ui.topMargin(this, tvWifiHint, 10);
        infoCard.addView(tvWifiHint);
        root.addView(infoCard);

        LinearLayout testCard = Ui.card(this);
        testCard.addView(Ui.tv(this, "延迟测试（TCP 握手）", 14, Ui.TITLE));
        tvAvg = Ui.mono(this, "--", 30, Ui.ACCENT, true);
        Ui.topMargin(this, tvAvg, 6);
        testCard.addView(tvAvg);
        tvLoss = Ui.tv(this, "丢包率 --", 13, Ui.LABEL);
        Ui.topMargin(this, tvLoss, 4);
        testCard.addView(tvLoss);

        btnTest = new Button(this);
        btnTest.setText("测 8 次");
        btnTest.setAllCaps(false);
        Ui.topMargin(this, btnTest, 10);
        btnTest.setOnClickListener(v -> runTest());
        testCard.addView(btnTest);
        root.addView(testCard);

        LinearLayout detailCard = Ui.card(this);
        detailCard.addView(Ui.tv(this, "每次结果", 13, Ui.LABEL));
        tvDetail = Ui.mono(this, "--", 12, Ui.DIM, false);
        Ui.topMargin(this, tvDetail, 6);
        detailCard.addView(tvDetail);

        TextView note = Ui.tv(this, "测量方式是连接 223.5.5.5:443 的 TCP 握手耗时，失败时退到百度。"
                + "安卓不允许普通应用发 ICMP ping，所以不走 ping 命令。", 11, Ui.DIM);
        Ui.topMargin(this, note, 12);
        detailCard.addView(note);
        root.addView(detailCard);

        setContentView(Ui.page(this, root));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (needLocationPermission()) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 1);
        }
        loadWifi();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1) {
            loadWifi();
        }
    }

    private boolean needLocationPermission() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED;
    }

    private void loadWifi() {
        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        if (wm == null) {
            tvSsid.setText("不可用");
            return;
        }
        WifiInfo info = wm.getConnectionInfo();
        if (info == null) {
            tvSsid.setText("未连接");
            return;
        }

        String rawSsid = Net.cleanSsid(info.getSSID());
        boolean readable = Net.isSsidReadable(rawSsid);
        if (readable) {
            tvSsid.setText(rawSsid);
            tvWifiHint.setText("");
        } else if (needLocationPermission()) {
            tvSsid.setText("需要定位权限");
            tvWifiHint.setText("安卓 8.1 起，读取 WiFi 名称必须授予「位置信息」权限（不会记录你的位置）。点开本页时会自动申请。");
        } else if (!isLocationOn()) {
            tvSsid.setText("定位开关已关闭");
            tvWifiHint.setText("系统定位总开关关闭时，WiFi 名称同样读不到。到系统设置里打开定位即可。");
        } else {
            tvSsid.setText("读取受限");
            tvWifiHint.setText("这台设备的系统不允许读取 WiFi 名称，其他信息仍然可用。");
        }

        int rssi = info.getRssi();
        String quality;
        if (rssi >= -50) {
            quality = "很强";
        } else if (rssi >= -65) {
            quality = "良好";
        } else if (rssi >= -75) {
            quality = "一般";
        } else {
            quality = "偏弱";
        }
        tvRssi.setText(String.format(Locale.US, "%d dBm（%s）", rssi, quality));
        tvLink.setText(String.format(Locale.US, "%d Mbps", info.getLinkSpeed()));
        int ip = info.getIpAddress();
        tvIp.setText(ip == 0 ? "--" : ((ip & 0xff) + "." + ((ip >> 8) & 0xff)
                + "." + ((ip >> 16) & 0xff) + "." + ((ip >> 24) & 0xff)));
    }

    private boolean isLocationOn() {
        try {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) {
                return true;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                return lm.isLocationEnabled();
            }
            return lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        } catch (Exception e) {
            return true;
        }
    }

    private void runTest() {
        if (testing) {
            return;
        }
        testing = true;
        btnTest.setEnabled(false);
        btnTest.setText("测试中…");
        tvDetail.setText("--");

        new Thread(() -> {
            List<Long> results = new ArrayList<>();
            int fail = 0;
            final int total = 8;
            for (int i = 0; i < total; i++) {
                long cost = Net.ping();
                if (cost >= 0) {
                    results.add(cost);
                } else {
                    fail++;
                }
                final int progress = i + 1;
                runOnUiThread(() -> btnTest.setText("测试中 " + progress + "/" + total));
            }

            long min = Long.MAX_VALUE, max = 0, sum = 0;
            for (long v : results) {
                min = Math.min(min, v);
                max = Math.max(max, v);
                sum += v;
            }
            long avg = results.isEmpty() ? -1 : sum / results.size();
            double loss = fail * 100.0 / total;
            StringBuilder sb = new StringBuilder();
            for (long v : results) {
                sb.append(v).append("ms  ");
            }
            if (fail > 0) {
                sb.append("超时 ×").append(fail);
            }

            final String avgText = avg < 0 ? "全部超时" : avg + " ms";
            final String detailText = sb.length() == 0
                    ? ("失败原因：" + (Net.lastError.isEmpty() ? "未知" : Net.lastError))
                    : sb.toString().trim();
            final String rangeText = results.isEmpty() ? "丢包率 100%"
                    : String.format(Locale.US, "丢包率 %.0f%% · 最小 %dms · 最大 %dms", loss, min, max);

            handler.post(() -> {
                tvAvg.setText(avgText);
                tvAvg.setTextColor(avg < 0 ? 0xFFF87171 : Ui.ACCENT);
                tvLoss.setText(rangeText);
                tvDetail.setText(detailText);
                btnTest.setEnabled(true);
                btnTest.setText("测 8 次");
                testing = false;
            });
        }).start();
    }
}