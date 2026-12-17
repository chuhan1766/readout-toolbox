package com.readout.toolbox;

import android.app.Activity;
import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 今日各应用使用时长（需要「使用情况访问」权限） */
public class UsageStatsActivity extends Activity {

    private LinearLayout listContainer;
    private TextView tvHint;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = Ui.column(this);
        root.addView(Ui.header(this, "使用时长"));

        LinearLayout card = Ui.card(this);
        tvHint = Ui.tv(this, "读取中…", 12, Ui.LABEL);
        card.addView(tvHint);

        Button open = new Button(this);
        open.setText("打开使用情况权限设置");
        open.setAllCaps(false);
        Ui.topMargin(this, open, 10);
        open.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            } catch (Exception ignored) {
            }
        });
        card.addView(open);
        root.addView(card);

        LinearLayout listCard = Ui.card(this);
        listContainer = Ui.column(this);
        listCard.addView(listContainer);
        root.addView(listCard);

        setContentView(Ui.page(this, root));
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private boolean hasPermission() {
        AppOpsManager appOps = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
        int mode;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            mode = appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(), getPackageName());
        } else {
            mode = appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(), getPackageName());
        }
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    private void load() {
        listContainer.removeAllViews();

        if (!hasPermission()) {
            tvHint.setText("系统拒绝了「使用情况访问」权限");
            tvHint.setTextColor(0xFFF87171);
            showBlockedGuide();
            return;
        }

        tvHint.setTextColor(Ui.LABEL);
        UsageStatsManager usm = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
        Calendar start = Calendar.getInstance();
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);

        Map<String, UsageStats> map = usm.queryAndAggregateUsageStats(
                start.getTimeInMillis(), System.currentTimeMillis());

        List<UsageStats> stats = new ArrayList<>(map.values());
        Collections.sort(stats, (a, b) -> Long.compare(b.getTotalTimeInForeground(), a.getTotalTimeInForeground()));

        long total = 0;
        int shown = 0;
        PackageManager pm = getPackageManager();

        for (UsageStats s : stats) {
            long time = s.getTotalTimeInForeground();
            if (time < 60_000L) {
                continue;
            }
            total += time;
            if (shown < 10) {
                addRow(labelOf(pm, s.getPackageName()), minutes(time), true);
                shown++;
            }
        }

        tvHint.setText(shown == 0
                ? "今天还没有记录到使用数据"
                : String.format(Locale.US, "今日总计 %s", minutes(total)));
    }

    /** 权限被系统拦截时的引导：给出三条可操作的路 */
    private void showBlockedGuide() {
        LinearLayout card = Ui.card(this);

        TextView why = Ui.tv(this,
                "这是 HyperOS / MIUI 对「非应用商店来源」应用的限制，系统直接拒绝，App 自己改代码绕不过去。下面任选一条即可。",
                12, Ui.LABEL);
        card.addView(why);

        card.addView(sectionTitle("方法一 · 用电脑 adb 授权（最稳，一次搞定）"));
        TextView step1 = Ui.tv(this,
                "手机连电脑并开启 USB 调试，执行下面这条命令，然后回到本页点重新检测：",
                12, Ui.LABEL);
        Ui.topMargin(this, step1, 6);
        card.addView(step1);

        final String cmd = "adb shell appops set " + getPackageName() + " GET_USAGE_STATS allow";
        TextView code = Ui.mono(this, cmd, 11, Ui.ACCENT, true);
        code.setTextIsSelectable(true);
        Ui.topMargin(this, code, 6);
        card.addView(code);

        Button copy = new Button(this);
        copy.setText("复制命令");
        copy.setAllCaps(false);
        Ui.topMargin(this, copy, 6);
        copy.setOnClickListener(v -> {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(android.content.ClipData.newPlainText("cmd", cmd));
                android.widget.Toast.makeText(this, "已复制", android.widget.Toast.LENGTH_SHORT).show();
            }
        });
        card.addView(copy);

        card.addView(sectionTitle("方法二 · 在系统设置里手动开"));
        card.addView(Ui.tv(this,
                "设置 → 应用设置 → 应用管理 → 读数工具箱 → 权限管理 → 使用情况访问。"
                        + "如果这个开关是灰的点不动，说明被系统拦住了，走方法一或方法三。",
                12, Ui.LABEL));

        card.addView(sectionTitle("方法三 · 临时关掉系统限制"));
        card.addView(Ui.tv(this,
                "设置 → 隐私保护 → 特殊权限设置 → 使用情况访问，找到本应用允许；"
                        + "或者开发者选项里关闭「MIUI 优化」后重试（关闭后部分系统功能会受影响）。",
                12, Ui.LABEL));

        Button recheck = new Button(this);
        recheck.setText("重新检测");
        recheck.setAllCaps(false);
        Ui.topMargin(this, recheck, 12);
        recheck.setOnClickListener(v -> load());
        card.addView(recheck);

        listContainer.addView(card);
    }

    private TextView sectionTitle(String text) {
        TextView t = Ui.tv(this, text, 13, Ui.TITLE);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        Ui.topMargin(this, t, 16);
        return t;
    }

    private void addRow(String name, String value, boolean strong) {
        LinearLayout row = Ui.rowLine(this);
        TextView l = Ui.tv(this, name, 14, strong ? Ui.TITLE : Ui.LABEL);
        l.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        l.setSingleLine(true);
        l.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(l);
        row.addView(Ui.mono(this, value, 13, Ui.ACCENT, false));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 10);
        listContainer.addView(row, lp);
    }

    private String labelOf(PackageManager pm, String pkg) {
        try {
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(info).toString();
        } catch (Exception e) {
            return pkg;
        }
    }

    private String minutes(long ms) {
        long m = ms / 60_000L;
        if (m >= 60) {
            return String.format(Locale.US, "%d 小时 %d 分", m / 60, m % 60);
        }
        return m + " 分钟";
    }
}