package com.readout.toolbox;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 充电监测：每秒读一次系统充电数据，实时给功率/温度/限流判断，并把整段记录画成曲线。
 * 只读公开 API，不碰充电协议，也不改系统设置——它帮你看清"为什么慢"，而不是假装能加速。
 */
public class ChargeMonitorActivity extends Activity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<ChargeLog.Sample> points = new ArrayList<>();

    private TextView tvPower;
    private TextView tvStatus;
    private TextView tvCurrent;
    private TextView tvVoltage;
    private TextView tvTemp;
    private TextView tvDuration;
    private TextView tvTipTitle;
    private TextView tvTipBody;
    private TextView tvStats;
    private ChargeCurveView curve;

    private float peakW;
    private int startLevel = -1;
    private long sessionStart;
    private boolean wasCharging;
    private boolean opened;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            sample();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout content = Ui.column(this);
        content.addView(Ui.header(this, "充电监测"));

        TextView sub = Ui.tv(this, "每秒刷新，只读系统数据。App 改不了充电功率，但能告诉你现在到底快不快、卡在哪。", 12, Ui.DIM);
        Ui.topMargin(this, sub, 6);
        content.addView(sub);

        // 实时数据
        LinearLayout liveCard = Ui.card(this);
        tvPower = Ui.tv(this, "-- W", 34, Ui.TITLE);
        liveCard.addView(tvPower);

        tvStatus = Ui.tv(this, "读取中…", 13, Ui.LABEL);
        Ui.topMargin(this, tvStatus, 4);
        liveCard.addView(tvStatus);

        LinearLayout row1 = Ui.rowLine(this);
        Ui.topMargin(this, row1, 14);
        tvCurrent = valueCell(row1, "电流");
        tvVoltage = valueCell(row1, "电压");
        tvTemp = valueCell(row1, "电池温度");
        liveCard.addView(row1);

        tvDuration = Ui.tv(this, "本次记录：--", 12, Ui.DIM);
        Ui.topMargin(this, tvDuration, 12);
        liveCard.addView(tvDuration);
        content.addView(liveCard);

        // 判读
        LinearLayout tipCard = Ui.card(this);
        tvTipTitle = Ui.tv(this, "判断中…", 15, Ui.TITLE);
        tipCard.addView(tvTipTitle);
        tvTipBody = Ui.tv(this, "", 12, Ui.LABEL);
        tvTipBody.setLineSpacing(Ui.dp(this, 3), 1f);
        Ui.topMargin(this, tvTipBody, 8);
        tipCard.addView(tvTipBody);
        content.addView(tipCard);

        // 曲线
        LinearLayout curveCard = Ui.card(this);
        LinearLayout legend = Ui.rowLine(this);
        legend.addView(Ui.tv(this, "功率曲线", 13, Ui.LABEL),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        legend.addView(Ui.tv(this, "— 功率", 11, Ui.ACCENT));
        TextView legendGap = Ui.tv(this, "   ", 11, Ui.DIM);
        legend.addView(legendGap);
        legend.addView(Ui.tv(this, "— 温度", 11, Ui.AMBER));
        curveCard.addView(legend);

        curve = new ChargeCurveView(this);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 150));
        clp.topMargin = Ui.dp(this, 10);
        curve.setLayoutParams(clp);
        curveCard.addView(curve);

        tvStats = Ui.tv(this, "峰值 --，平均 --，最高温 --", 11, Ui.DIM);
        Ui.topMargin(this, tvStats, 10);
        curveCard.addView(tvStats);
        content.addView(curveCard);

        // 操作
        LinearLayout actCard = Ui.card(this);
        actCard.addView(Ui.tv(this, "记录", 12, Ui.LABEL));

        LinearLayout btnRow = Ui.rowLine(this);
        Ui.topMargin(this, btnRow, 10);
        btnRow.addView(smallButton("导出 CSV", v -> export()));
        btnRow.addView(smallButton("分享小结", v -> ShareUtil.share(this, "充电记录小结",
                ChargeLog.summary(ChargeLog.lastSession(this)))));
        btnRow.addView(smallButton("清空记录", v -> {
            ChargeLog.clear(this);
            points.clear();
            peakW = 0;
            startLevel = -1;
            sessionStart = 0;
            curve.setData(points);
            tvStats.setText("峰值 --，平均 --，最高温 --");
            Toast.makeText(this, "记录已清空", Toast.LENGTH_SHORT).show();
        }));
        actCard.addView(btnRow);

        TextView note = Ui.tv(this, "CSV 存在应用自己的外部目录，文件名「充电记录-日期-时间.csv」，"
                + "可以直接用文件管理器或表格软件打开。数据只在本机。", 11, Ui.DIM);
        note.setLineSpacing(Ui.dp(this, 2), 1f);
        Ui.topMargin(this, note, 10);
        actCard.addView(note);
        content.addView(actCard);

        setContentView(Ui.page(this, content));
    }

    private TextView valueCell(LinearLayout parent, String label) {
        LinearLayout col = Ui.column(this);
        TextView v = Ui.tv(this, "--", 15, Ui.TITLE);
        col.addView(v);
        TextView l = Ui.tv(this, label, 11, Ui.DIM);
        Ui.topMargin(this, l, 2);
        col.addView(l);
        parent.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return v;
    }

    private Button smallButton(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setTextColor(Ui.TITLE);
        b.setBackground(Ui.rounded(this, Ui.CARD_ALT, 12, Ui.STROKE));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        int gap = Ui.dp(this, 4);
        lp.setMargins(gap, 0, gap, 0);
        b.setLayoutParams(lp);
        return b;
    }

    @Override
    protected void onResume() {
        super.onResume();
        opened = true;
        loadExisting();
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        opened = false;
        handler.removeCallbacks(tick);
    }

    /** 接着上一次的记录画，别一进页面就空白 */
    private void loadExisting() {
        ChargeLog.Session s = ChargeLog.lastSession(this);
        points.clear();
        points.addAll(s.samples);
        peakW = s.peakPowerW();
        startLevel = s.startLevel > 0 ? s.startLevel : (s.isEmpty() ? -1 : s.samples.get(0).level);
        sessionStart = s.startMs;
        curve.setData(points);
    }

    private void sample() {
        if (!opened) {
            return;
        }
        Intent it = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (it == null) {
            return;
        }

        int level = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = it.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int levelPct = scale > 0 ? level * 100 / scale : level;
        int voltageMv = it.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
        int tempTenth = it.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
        int status = it.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
        int plugged = it.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);

        BatteryManager bm = (BatteryManager) getSystemService(BATTERY_SERVICE);
        int currentMa = 0;
        boolean currentKnown = false;
        if (bm != null) {
            int ua = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            // 不支持时会返回 Integer.MIN_VALUE
            if (ua != Integer.MIN_VALUE && ua != 0) {
                currentMa = ua / 1000;
                currentKnown = true;
            }
        }

        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL;
        float powerW = Math.abs(currentMa) * voltageMv / 1000f / 1000f;
        float tempC = tempTenth / 10f;

        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        boolean screenOn = pm != null && pm.isInteractive();

        // ---------- 显示 ----------
        if (currentKnown && powerW > 0.05f) {
            tvPower.setText(String.format(Locale.US, "%.1f W", powerW));
        } else {
            tvPower.setText("-- W");
        }
        tvCurrent.setText(currentKnown ? Fmt.current(currentMa) : "不支持");
        tvVoltage.setText(voltageMv > 0 ? String.format(Locale.US, "%.2f V", voltageMv / 1000f) : "--");
        tvTemp.setText(tempTenth > 0 ? String.format(Locale.US, "%.1f ℃", tempC) : "--");

        String statusText;
        if (charging) {
            statusText = (plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS ? "无线充电中" : "正在充电")
                    + " · " + levelPct + "%";
        } else if (plugged != 0) {
            statusText = "已插线，未充电 · " + levelPct + "%";
        } else {
            statusText = "未充电 · " + levelPct + "%";
        }
        tvStatus.setText(statusText);

        // ---------- 记录 ----------
        if (charging && !wasCharging) {
            // 新插上：如果上次记录的电量比现在高不少，说明中间断开过，开一段新的
            boolean restart = points.isEmpty()
                    || (startLevel > 0 && startLevel - levelPct >= 3)
                    || (points.size() > 0 && points.get(points.size() - 1).level - levelPct >= 3);
            if (restart) {
                ChargeLog.startSession(this, levelPct);
                points.clear();
                peakW = 0;
                sessionStart = System.currentTimeMillis();
                startLevel = levelPct;
            }
        }
        wasCharging = charging;

        if (charging && currentKnown) {
            long now = System.currentTimeMillis();
            ChargeLog.append(this, levelPct, currentMa, voltageMv, tempTenth);
            if (points.isEmpty() || now - points.get(points.size() - 1).t >= 1800) {
                points.add(new ChargeLog.Sample(now, levelPct, currentMa, voltageMv, tempTenth));
                if (points.size() > 6000) {
                    points.remove(0);
                }
                peakW = Math.max(peakW, powerW);
                curve.setData(points);
            }
        }

        if (sessionStart > 0 && charging) {
            tvDuration.setText("本次记录：" + Fmt.duration(System.currentTimeMillis() - sessionStart)
                    + " · " + points.size() + " 个点");
        } else if (!points.isEmpty()) {
            long from = points.get(0).t;
            long to = points.get(points.size() - 1).t;
            tvDuration.setText("上一段记录：" + ((to - from) / 60000) + " 分钟 · "
                    + points.size() + " 个点（插上充电器会接着记）");
        } else {
            tvDuration.setText("本次记录：未开始（插上充电器自动开始）");
        }

        ChargeLog.Session tmp = new ChargeLog.Session();
        tmp.samples.addAll(points);
        tvStats.setText(String.format(Locale.US, "峰值 %.1f W，平均 %.1f W，最高温 %.1f ℃",
                tmp.peakPowerW(), tmp.avgPowerW(), tmp.maxTempC()));

        // ---------- 判读 ----------
        ChargeAdvisor.Tip tip;
        if (!currentKnown && charging) {
            tip = new ChargeAdvisor.Tip("这台设备不开放电流读数",
                    "系统没有提供实时电流（部分厂商会屏蔽），所以功率算不出来，曲线也画不了。"
                            + "温度和电量还能看：温度偏高同样会让充电变慢，先降温。", ChargeAdvisor.WARN);
        } else {
            tip = ChargeAdvisor.judge(charging, plugged, powerW, peakW, tempC, levelPct, screenOn);
        }
        tvTipTitle.setText(tip.title);
        tvTipTitle.setTextColor(tip.color());
        tvTipBody.setText(tip.body);
    }

    private void export() {
        File f = ChargeLog.exportCsv(this);
        if (f == null) {
            Toast.makeText(this, "还没有记录，先插上充电器待一会儿", Toast.LENGTH_SHORT).show();
            return;
        }
        android.content.ClipboardManager cm =
                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(android.content.ClipData.newPlainText("充电记录路径", f.getAbsolutePath()));
        }
        Toast.makeText(this, "已导出 " + f.getName() + "，完整路径已复制", Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(tick);
    }
}
