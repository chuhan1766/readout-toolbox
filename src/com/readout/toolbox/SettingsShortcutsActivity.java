package com.readout.toolbox;

import android.app.Activity;
import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.Process;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 设置快捷入口：把系统里藏得深的页面一次点到位。
 * 带状态的项会显示「已开 / 未开」，进不去时退回应用详情页，不会白点。
 */
public class SettingsShortcutsActivity extends Activity {

    private boolean builtOnce;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        build();
        builtOnce = true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 从系统设置回来后状态可能变了，重建一次
        if (builtOnce) {
            build();
        }
    }

    private void build() {
        LinearLayout content = Ui.column(this);
        content.addView(Ui.header(this, "设置快捷入口"));

        TextView sub = Ui.tv(this, "系统里藏得比较深的页面，这里一次点到位。带状态的项目显示当前是否已打开。", 12, Ui.DIM);
        Ui.topMargin(this, sub, 6);
        content.addView(sub);

        // ---------- 本应用相关 ----------
        LinearLayout appCard = card("本应用的权限");
        addStatusRow(appCard, "通知权限", "掉帧、充满、番茄钟提醒都靠它",
                notifGranted(), "已允许", "未允许",
                intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        addStatusRow(appCard, "悬浮窗权限", "显示在其他应用上层",
                overlayGranted(), "已允许", "未允许",
                intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                        .setData(Uri.parse("package:" + getPackageName())));
        addStatusRow(appCard, "使用情况访问", "「使用时长」页需要它",
                usageGranted(), "已允许", "未允许",
                intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        addStatusRow(appCard, "电池优化", "加入白名单后后台更稳定",
                ignoringBattery(), "已忽略优化", "仍受优化",
                intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        addRow(appCard, "应用详情", "权限、存储、强行停止都在这一页",
                intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:" + getPackageName())));
        content.addView(appCard);

        // ---------- 系统页面 ----------
        LinearLayout sysCard = card("系统页面");
        addRow(sysCard, "开发者选项", "USB 调试、无线调试、动画倍速",
                intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        addRow(sysCard, "电池用量", "哪个应用在吃电",
                intent(Intent.ACTION_POWER_USAGE_SUMMARY));
        addRow(sysCard, "显示设置", "刷新率、亮度、字体大小",
                intent(Settings.ACTION_DISPLAY_SETTINGS));
        addRow(sysCard, "声音设置", "媒体音量、铃声",
                intent(Settings.ACTION_SOUND_SETTINGS));
        addRow(sysCard, "输入法设置", "切换和配置键盘",
                intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
        addRow(sysCard, "应用管理", "全部应用的安装与权限",
                intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS));
        addRow(sysCard, "Wi-Fi", "当前网络与已保存网络",
                intent(Settings.ACTION_WIFI_SETTINGS));
        content.addView(sysCard);

        TextView tip = Ui.tv(this, "系统或厂商可能隐藏部分页面，点不进去时会自动退回应用详情页。", 11, Ui.DIM);
        Ui.topMargin(this, tip, 14);
        content.addView(tip);

        setContentView(Ui.page(this, content));
    }

    // ---------------- 行 ----------------

    private LinearLayout card(String title) {
        LinearLayout card = Ui.card(this);
        TextView t = Ui.tv(this, title, 13, Ui.LABEL);
        card.addView(t);
        return card;
    }

    private void addRow(LinearLayout card, String title, String desc, Intent target) {
        LinearLayout row = row(title, desc, null, null);
        row.setOnClickListener(v -> jump(target));
        card.addView(row);
    }

    private void addStatusRow(LinearLayout card, String title, String desc,
                              boolean on, String onText, String offText, Intent target) {
        LinearLayout row = row(title, desc, on ? onText : offText, on ? Ui.GREEN : Ui.AMBER);
        row.setOnClickListener(v -> jump(target));
        card.addView(row);
    }

    private LinearLayout row(String title, String desc, String status, Integer statusColor) {
        LinearLayout row = Ui.rowLine(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 14);
        row.setLayoutParams(lp);
        row.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));

        LinearLayout textCol = Ui.column(this);
        textCol.addView(Ui.tv(this, title, 15, Ui.TITLE));
        TextView d = Ui.tv(this, desc, 11, Ui.DIM);
        Ui.topMargin(this, d, 3);
        textCol.addView(d);
        row.addView(textCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (status != null) {
            TextView s = Ui.tv(this, status, 12, statusColor == null ? Ui.DIM : statusColor);
            row.addView(s);
        } else {
            row.addView(Ui.tv(this, "›", 18, Ui.DIM));
        }
        return row;
    }

    // ---------------- 跳转 ----------------

    private Intent intent(String action) {
        return new Intent(action);
    }

    @SuppressWarnings("unused")
    private Intent settingsIntent(String action) {
        return new Intent(action);
    }

    private void jump(Intent target) {
        try {
            startActivity(target);
        } catch (ActivityNotFoundException | SecurityException e) {
            // 有的系统把这页藏了，退回应用详情，至少不让用户点了没反应
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {
                Toast.makeText(this, "这个页面在当前系统上打不开", Toast.LENGTH_SHORT).show();
            }
        }
    }

    // ---------------- 状态 ----------------

    private boolean overlayGranted() {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
    }

    private boolean notifGranted() {
        if (Build.VERSION.SDK_INT < 24) {
            return true;
        }
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        return nm != null && nm.areNotificationsEnabled();
    }

    private boolean ignoringBattery() {
        if (Build.VERSION.SDK_INT < 23) {
            return false;
        }
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    @SuppressWarnings("deprecation")
    private boolean usageGranted() {
        AppOpsManager ops = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
        if (ops == null) {
            return false;
        }
        int mode;
        if (Build.VERSION.SDK_INT >= 29) {
            mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(), getPackageName());
        } else {
            mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(), getPackageName());
        }
        return mode == AppOpsManager.MODE_ALLOWED;
    }
}
