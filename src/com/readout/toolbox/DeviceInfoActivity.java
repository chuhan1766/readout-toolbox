package com.readout.toolbox;

import android.app.Activity;
import android.app.ActivityManager;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.Display;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/** 设备信息 */
public class DeviceInfoActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = Ui.column(this);
        root.addView(Ui.header(this, "设备信息"));

        LinearLayout card = Ui.card(this);
        addRow(card, "品牌型号", Build.BRAND + " " + Build.MODEL);
        addRow(card, "设备代号", Build.DEVICE);
        addRow(card, "芯片", socModel());
        addRow(card, "架构", Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "--");
        addRow(card, "系统", "Android " + Build.VERSION.RELEASE + "（API " + Build.VERSION.SDK_INT + "）");
        root.addView(card);

        LinearLayout screenCard = Ui.card(this);
        Display display = getWindowManager().getDefaultDisplay();
        DisplayMetrics real = new DisplayMetrics();
        display.getRealMetrics(real);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        addRow(screenCard, "分辨率", real.widthPixels + " × " + real.heightPixels);
        addRow(screenCard, "刷新率", String.format(Locale.US, "%.0f Hz", display.getRefreshRate()));
        addRow(screenCard, "屏幕密度", dm.densityDpi + " dpi");
        addRow(screenCard, "密度倍数", String.format(Locale.US, "%.2f", dm.density));
        root.addView(screenCard);

        LinearLayout memCard = Ui.card(this);
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        addRow(memCard, "内存", gb(mi.totalMem) + "（可用 " + gb(mi.availMem) + "）");

        StatFs data = new StatFs(Environment.getDataDirectory().getPath());
        long total = data.getBlockCountLong() * data.getBlockSizeLong();
        long free = data.getAvailableBlocksLong() * data.getBlockSizeLong();
        addRow(memCard, "存储", gb(total) + "（可用 " + gb(free) + "）");
        addRow(memCard, "开机时长", Fmt.duration(SystemClock.elapsedRealtime()));
        root.addView(memCard);

        LinearLayout netCard = Ui.card(this);
        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        if (wm != null) {
            WifiInfo info = wm.getConnectionInfo();
            String rawSsid = info == null ? null : Net.cleanSsid(info.getSSID());
            if (rawSsid == null || !Net.isSsidReadable(rawSsid)) {
                addRow(netCard, "WiFi", "读不到名称（需定位权限或定位开关）");
            } else {
                addRow(netCard, "WiFi", rawSsid);
            }
            if (info != null) {
                addRow(netCard, "本机 IP", intToIp(info.getIpAddress()));
            }
        } else {
            addRow(netCard, "WiFi", "不可用");
        }
        root.addView(netCard);

        setContentView(Ui.page(this, root));
    }

    private void addRow(LinearLayout card, String label, String value) {
        TextView v = Ui.tv(this, value, 14, Ui.TITLE);
        card.addView(Ui.kvRow(this, label, v));
    }

    private String socModel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            String soc = Build.SOC_MODEL;
            if (soc != null && !soc.isEmpty() && !"unknown".equals(soc)) {
                return soc;
            }
        }
        return Build.HARDWARE;
    }

    private String gb(long bytes) {
        return String.format(Locale.US, "%.1f GB", bytes / 1073741824f);
    }

    private String intToIp(int ip) {
        if (ip == 0) {
            return "--";
        }
        return (ip & 0xff) + "." + ((ip >> 8) & 0xff) + "." + ((ip >> 16) & 0xff) + "." + ((ip >> 24) & 0xff);
    }
}