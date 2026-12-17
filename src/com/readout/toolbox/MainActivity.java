package com.readout.toolbox;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Animation;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.TranslateAnimation;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 工具箱主界面：电池 / 帧率 / 工具 / 设置 四个标签 */
public class MainActivity extends Activity implements FpsMeter.Listener {

    private static final int REQ_OVERLAY = 1001;
    private static final int REQ_NOTIFY = 1002;

    private static final int TAB_BATTERY = 0;
    private static final int TAB_FPS = 1;
    private static final int TAB_TOOLS = 2;
    private static final int TAB_SETTINGS = 3;

    // 电池页
    private TextView tvLevel, tvStatus, tvCurrent, tvCurrentHint, tvVoltage, tvPower, tvTemp, tvUpdate;
    private TextView tvChargingDuration, tvUsageDuration;
    private ProgressBar pbLevel;
    private CurrentGraphView curGraph;

    // 电池体检
    private TextView tvReport;
    private Button btnReport, btnShareReport;
    private String lastReport;

    // 帧率页
    private TextView tvFpsBig, tvFpsAvg, tvFpsMin, tvFpsMax, tvTempFps, tvDropCount;
    private FpsGraphView fpsGraphBig;
    private Switch swDropAlert;

    // 工具页
    private EditText etToolSearch;
    private LinearLayout toolList;
    private TextView tvToolEmpty;
    private List<ToolRegistry.Tool> allTools;
    private final java.util.Set<String> favorites = new java.util.HashSet<>();

    // 设置页
    private Button btnOverlay;
    private Switch swSitting, swWater;

    // 导航
    private View pageBattery, pageFps, pageTools, pageSettings;
    private TextView tabBattery, tabFps, tabTools, tabSettings;
    private int currentTab = TAB_BATTERY;

    private BatteryManager batteryManager;
    private SessionTimer sessionTimer;
    private SharedPreferences prefs;
    private int voltageMv = -1;
    private boolean charging = false;
    private int lastLevel = -1;
    private int lastPlugged = 0;
    private float lastCurrentMa = Float.NaN;
    private float lastTempC = Float.NaN;
    private boolean receiverRegistered = false;
    private boolean startOverlayAfterGrant = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());
    private final int[] history = new int[FpsMeter.HISTORY_SIZE];
    private final int[] currentHistory = new int[CurrentMeter.HISTORY_SIZE];

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refreshCurrent();
            handler.postDelayed(this, 1000);
        }
    };

    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL
                    || plugged != 0;

            voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
            lastPlugged = plugged;

            int tempTenth = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
            lastTempC = tempTenth == Integer.MIN_VALUE ? Float.NaN : tempTenth / 10f;
            tvTemp.setText(tempTenth == Integer.MIN_VALUE
                    ? "--"
                    : String.format(Locale.US, "%.1f ℃", tempTenth / 10f));
            tvTempFps.setText(tempTenth == Integer.MIN_VALUE
                    ? "--℃"
                    : String.format(Locale.US, "%.1f℃", tempTenth / 10f));

            int percent = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (percent >= 0 && scale > 0) {
                percent = percent * 100 / scale;
            } else {
                percent = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            }
            lastLevel = percent;
            showLevel(percent);

            tvStatus.setText(statusText(status, plugged));
            tvStatus.setTextColor(charging ? 0xFF4ADE80 : 0xFF8A94A6);

            sessionTimer.update(charging);
            tvChargingDuration.setText(sessionTimer.chargingDurationText());
            tvUsageDuration.setText(sessionTimer.usageDurationText());

            tvVoltage.setText(voltageMv > 0
                    ? String.format(Locale.US, "%.2f V", voltageMv / 1000f)
                    : "--");
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences("app_settings", MODE_PRIVATE);
        batteryManager = (BatteryManager) getSystemService(BATTERY_SERVICE);
        sessionTimer = new SessionTimer(this);

        bindBatteryPage();
        bindFpsPage();
        bindSettingsPage();
        bindNavigation();
        bindToolsPage();

        showTab(TAB_BATTERY);
    }

    private void bindBatteryPage() {
        tvLevel = (TextView) findViewById(R.id.tvLevel);
        tvStatus = (TextView) findViewById(R.id.tvStatus);
        tvCurrent = (TextView) findViewById(R.id.tvCurrent);
        tvCurrentHint = (TextView) findViewById(R.id.tvCurrentHint);
        tvVoltage = (TextView) findViewById(R.id.tvVoltage);
        tvPower = (TextView) findViewById(R.id.tvPower);
        tvTemp = (TextView) findViewById(R.id.tvTemp);
        tvUpdate = (TextView) findViewById(R.id.tvUpdate);
        tvChargingDuration = (TextView) findViewById(R.id.tvChargingDuration);
        tvUsageDuration = (TextView) findViewById(R.id.tvUsageDuration);
        pbLevel = (ProgressBar) findViewById(R.id.pbLevel);
        curGraph = (CurrentGraphView) findViewById(R.id.curGraph);

        tvReport = (TextView) findViewById(R.id.tvReport);
        btnReport = (Button) findViewById(R.id.btnReport);
        btnShareReport = (Button) findViewById(R.id.btnShareReport);
        android.widget.Button btnChargeMonitor = (android.widget.Button) findViewById(R.id.btnChargeMonitor);
        if (btnChargeMonitor != null) {
            btnChargeMonitor.setOnClickListener(v -> open(ChargeMonitorActivity.class));
        }
        btnReport.setOnClickListener(v -> generateReport());
        btnShareReport.setOnClickListener(v -> shareReport());
        btnShareReport.setAlpha(0.45f);
        tvReport.setOnLongClickListener(v -> {
            if (lastReport != null) {
                ShareUtil.copy(this, "电池体检报告", lastReport);
            }
            return true;
        });
    }

    private void bindFpsPage() {
        tvFpsBig = (TextView) findViewById(R.id.tvFpsBig);
        tvFpsAvg = (TextView) findViewById(R.id.tvFpsAvg);
        tvFpsMin = (TextView) findViewById(R.id.tvFpsMin);
        tvFpsMax = (TextView) findViewById(R.id.tvFpsMax);
        tvTempFps = (TextView) findViewById(R.id.tvTempFps);
        tvDropCount = (TextView) findViewById(R.id.tvDropCount);
        fpsGraphBig = (FpsGraphView) findViewById(R.id.fpsGraphBig);
        swDropAlert = (Switch) findViewById(R.id.swDropAlert);

        swDropAlert.setChecked(prefs.getBoolean("alert_drop", true));
        swDropAlert.setOnCheckedChangeListener((buttonView, isChecked) ->
                prefs.edit().putBoolean("alert_drop", isChecked).apply());
    }

    private void bindSettingsPage() {
        btnOverlay = (Button) findViewById(R.id.btnOverlay);
        btnOverlay.setOnClickListener(v -> toggleOverlay());

        swSitting = (Switch) findViewById(R.id.swSitting);
        swWater = (Switch) findViewById(R.id.swWater);

        swSitting.setChecked(prefs.getBoolean("alert_sitting", false));
        swWater.setChecked(prefs.getBoolean("alert_water", false));

        swSitting.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean("alert_sitting", isChecked).apply();
            syncReminderService();
        });
        swWater.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean("alert_water", isChecked).apply();
            syncReminderService();
        });
    }

    private void bindNavigation() {
        pageBattery = findViewById(R.id.pageBattery);
        pageFps = findViewById(R.id.pageFps);
        pageTools = findViewById(R.id.pageTools);
        pageSettings = findViewById(R.id.pageSettings);

        tabBattery = (TextView) findViewById(R.id.tabBattery);
        tabFps = (TextView) findViewById(R.id.tabFps);
        tabTools = (TextView) findViewById(R.id.tabTools);
        tabSettings = (TextView) findViewById(R.id.tabSettings);

        tabBattery.setOnClickListener(v -> switchTab(TAB_BATTERY));
        tabFps.setOnClickListener(v -> switchTab(TAB_FPS));
        tabTools.setOnClickListener(v -> switchTab(TAB_TOOLS));
        tabSettings.setOnClickListener(v -> switchTab(TAB_SETTINGS));

        SwipeFrameLayout area = (SwipeFrameLayout) findViewById(R.id.swipeArea);
        if (area != null) {
            area.setOnSwipeListener(new SwipeFrameLayout.OnSwipeListener() {
                @Override
                public void onSwipeLeft() {
                    switchTab(currentTab + 1);
                }

                @Override
                public void onSwipeRight() {
                    switchTab(currentTab - 1);
                }
            });
        }
    }

    private void bindToolsPage() {
        etToolSearch = (EditText) findViewById(R.id.etToolSearch);
        toolList = (LinearLayout) findViewById(R.id.toolList);
        tvToolEmpty = (TextView) findViewById(R.id.tvToolEmpty);
        allTools = ToolRegistry.all();

        java.util.Set<String> saved = prefs.getStringSet("fav_tools", null);
        favorites.clear();
        if (saved != null) {
            favorites.addAll(saved);
        }

        etToolSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                renderTools(s == null ? "" : s.toString().trim());
            }
        });

        renderTools("");
    }

    /** 按关键词过滤，收藏的排前面，两列网格 */
    private void renderTools(String query) {
        toolList.removeAllViews();

        List<ToolRegistry.Tool> hit = new ArrayList<>();
        String q = query.toLowerCase();
        for (ToolRegistry.Tool t : allTools) {
            if (q.isEmpty()
                    || t.title.toLowerCase().contains(q)
                    || t.desc.toLowerCase().contains(q)
                    || t.keywords.toLowerCase().contains(q)) {
                hit.add(t);
            }
        }
        java.util.Collections.sort(hit, (a, b) -> {
            boolean fa = favorites.contains(a.key);
            boolean fb = favorites.contains(b.key);
            if (fa != fb) {
                return fa ? -1 : 1;
            }
            return 0;
        });

        tvToolEmpty.setVisibility(hit.isEmpty() ? View.VISIBLE : View.GONE);

        LinearLayout row = null;
        for (int i = 0; i < hit.size(); i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rp.topMargin = Ui.dp(this, 4);
                row.setLayoutParams(rp);
                toolList.addView(row);
            }
            row.addView(buildToolCard(hit.get(i)));
            if (i % 2 == 1 || i == hit.size() - 1) {
                if (i % 2 == 0) {
                    View spacer = new View(this);
                    LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                            0, Ui.dp(this, 1), 1f);
                    spacer.setLayoutParams(sp);
                    row.addView(spacer);
                }
            }
        }
    }

    private View buildToolCard(ToolRegistry.Tool tool) {
        boolean fav = favorites.contains(tool.key);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.rounded(this, Ui.CARD, 18, Ui.STROKE));
        int p = Ui.dp(this, 16);
        card.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        int m = Ui.dp(this, 6);
        lp.setMargins(m, m, m, m);
        card.setLayoutParams(lp);
        card.setClickable(true);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = Ui.tv(this, tool.title, 15, Ui.TITLE);
        title.setMaxLines(1);
        titleRow.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (fav) {
            TextView star = Ui.tv(this, "★", 13, Ui.AMBER);
            titleRow.addView(star);
        }
        card.addView(titleRow);

        TextView desc = Ui.tv(this, tool.desc, 11, Ui.DIM);
        desc.setMaxLines(1);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = Ui.dp(this, 4);
        card.addView(desc, dlp);

        card.setOnClickListener(v -> open(tool.target));
        card.setOnLongClickListener(v -> {
            if (favorites.contains(tool.key)) {
                favorites.remove(tool.key);
            } else {
                favorites.add(tool.key);
            }
            prefs.edit().putStringSet("fav_tools", new java.util.HashSet<>(favorites)).apply();
            renderTools(etToolSearch.getText().toString().trim());
            Toast.makeText(this, favorites.contains(tool.key) ? "已收藏" : "已取消收藏",
                    Toast.LENGTH_SHORT).show();
            return true;
        });
        return card;
    }

    private void open(Class<?> target) {
        startActivity(new Intent(this, target));
    }

    /** 切页并给新页面一个轻微横滑入场，紧跟手指方向 */
    private void switchTab(int tab) {
        if (tab == currentTab || tab < TAB_BATTERY || tab > TAB_SETTINGS) {
            return;
        }
        boolean forward = tab > currentTab;
        showTab(tab);

        View target = tab == TAB_BATTERY ? pageBattery
                : tab == TAB_FPS ? pageFps
                : tab == TAB_TOOLS ? pageTools : pageSettings;
        if (target == null) {
            return;
        }
        TranslateAnimation anim = new TranslateAnimation(
                Animation.RELATIVE_TO_SELF, forward ? 0.12f : -0.12f,
                Animation.RELATIVE_TO_SELF, 0f,
                Animation.RELATIVE_TO_SELF, 0f,
                Animation.RELATIVE_TO_SELF, 0f);
        anim.setDuration(200);
        anim.setInterpolator(new DecelerateInterpolator());
        target.startAnimation(anim);
    }

    private void showTab(int tab) {
        currentTab = tab;
        pageBattery.setVisibility(tab == TAB_BATTERY ? View.VISIBLE : View.GONE);
        pageFps.setVisibility(tab == TAB_FPS ? View.VISIBLE : View.GONE);
        pageTools.setVisibility(tab == TAB_TOOLS ? View.VISIBLE : View.GONE);
        pageSettings.setVisibility(tab == TAB_SETTINGS ? View.VISIBLE : View.GONE);

        int active = 0xFF4ADE80;
        int idle = 0xFF5B6675;
        tabBattery.setTextColor(tab == TAB_BATTERY ? active : idle);
        tabFps.setTextColor(tab == TAB_FPS ? active : idle);
        tabTools.setTextColor(tab == TAB_TOOLS ? active : idle);
        tabSettings.setTextColor(tab == TAB_SETTINGS ? active : idle);
    }

    @Override
    public void onBackPressed() {
        if (currentTab != TAB_BATTERY) {
            showTab(TAB_BATTERY);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!receiverRegistered) {
            registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            receiverRegistered = true;
        }
        handler.post(ticker);

        FpsMeter meter = FpsMeter.get();
        meter.addListener(this);
        meter.addConsumer(this);

        if (startOverlayAfterGrant && Settings.canDrawOverlays(this)) {
            startOverlayAfterGrant = false;
            startOverlayService();
        }
        refreshOverlayButton();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
        if (receiverRegistered) {
            unregisterReceiver(batteryReceiver);
            receiverRegistered = false;
        }
        FpsMeter meter = FpsMeter.get();
        meter.removeListener(this);
        meter.removeConsumer(this);
    }

    // ---------------- 帧率 ----------------

    @Override
    public void onFps(int fps) {
        tvFpsBig.setText(fps > 0 ? String.valueOf(fps) : "--");

        FpsMeter meter = FpsMeter.get();
        int count = meter.copyHistory(history);
        fpsGraphBig.setData(history, count);

        if (count > 0) {
            int sum = 0, min = Integer.MAX_VALUE, max = 0;
            for (int i = 0; i < count; i++) {
                sum += history[i];
                min = Math.min(min, history[i]);
                max = Math.max(max, history[i]);
            }
            tvFpsAvg.setText("平均 " + Math.round(sum / (float) count));
            tvFpsMin.setText("最低 " + min);
            tvFpsMax.setText("最高 " + max);
        } else {
            tvFpsAvg.setText("平均 --");
            tvFpsMin.setText("最低 --");
            tvFpsMax.setText("最高 --");
        }

        int drops = meter.getDropCount();
        tvDropCount.setText(drops > 0
                ? "本次已掉帧 " + drops + " 次（低于 45 FPS）"
                : "本次还没掉帧");
    }

    // ---------------- 悬浮窗 ----------------

    private void toggleOverlay() {
        if (OverlayService.running) {
            startService(new Intent(this, OverlayService.class).setAction(OverlayService.ACTION_HIDE));
            handler.postDelayed(this::refreshOverlayButton, 300);
            return;
        }

        if (!Settings.canDrawOverlays(this)) {
            startOverlayAfterGrant = true;
            Toast.makeText(this, "请先允许「显示在其他应用上层」", Toast.LENGTH_LONG).show();
            try {
                startActivityForResult(new Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())), REQ_OVERLAY);
            } catch (Exception e) {
                startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION), REQ_OVERLAY);
            }
            return;
        }

        requestNotificationPermissionIfNeeded();
        startOverlayService();
    }

    private void startOverlayService() {
        Intent intent = new Intent(this, OverlayService.class).setAction(OverlayService.ACTION_SHOW);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
        handler.postDelayed(this::refreshOverlayButton, 500);
    }

    private void refreshOverlayButton() {
        if (btnOverlay == null) {
            return;
        }
        boolean on = OverlayService.running;
        btnOverlay.setText(on ? "关闭悬浮窗" : "开启悬浮窗");
        btnOverlay.setTextColor(on ? 0xFFE5E7EB : 0xFF0E1116);
        btnOverlay.setBackgroundResource(on ? R.drawable.bg_card : R.drawable.bg_button);
    }

    private void syncReminderService() {
        boolean sitting = prefs.getBoolean("alert_sitting", false);
        boolean water = prefs.getBoolean("alert_water", false);
        if (sitting || water) {
            requestNotificationPermissionIfNeeded();
            Intent intent = new Intent(this, ReminderService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent);
            } else {
                startService(intent);
            }
        } else if (!ReminderService.pomodoroRunning) {
            stopService(new Intent(this, ReminderService.class));
        }
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_OVERLAY) {
            refreshOverlayButton();
        }
    }

    // ---------------- 电量数值 ----------------

    private void showLevel(int percent) {
        if (percent < 0) {
            tvLevel.setText("--");
            return;
        }
        tvLevel.setText(percent + "%");
        pbLevel.setProgress(Math.max(0, Math.min(100, percent)));
        if (percent <= 20) {
            tvLevel.setTextColor(0xFFF87171);
        } else if (percent <= 50) {
            tvLevel.setTextColor(0xFFFBBF24);
        } else {
            tvLevel.setTextColor(0xFFFFFFFF);
        }
    }

    private void refreshCurrent() {
        int microAmp;
        try {
            microAmp = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        } catch (Exception e) {
            microAmp = Integer.MIN_VALUE;
        }

        if (microAmp == Integer.MIN_VALUE) {
            lastCurrentMa = Float.NaN;
            tvCurrent.setText("不支持");
            tvCurrentHint.setText("这台设备的系统没有开放电流读数接口");
            tvPower.setText("--");
        } else {
            float milliAmp = microAmp / 1000f;
            lastCurrentMa = milliAmp;
            tvCurrent.setText(Fmt.current(milliAmp));
            CurrentMeter.push(milliAmp);

            boolean inflow = milliAmp < 0;
            if (charging) {
                tvCurrentHint.setText(inflow
                        ? "充电中：负号表示电流流入电池"
                        : "充电中：正值表示电流流出电池");
            } else {
                tvCurrentHint.setText(inflow
                        ? "放电中：负号表示电流流出电池"
                        : "放电中：正值表示电流流入电池");
            }

            if (voltageMv > 0) {
                float watt = Math.abs(milliAmp) / 1000f * (voltageMv / 1000f);
                tvPower.setText(String.format(Locale.US, "%.1f W", watt));
            } else {
                tvPower.setText("--");
            }
        }

        if (sessionTimer != null) {
            tvChargingDuration.setText(sessionTimer.chargingDurationText());
            tvUsageDuration.setText(sessionTimer.usageDurationText());
        }
        if (curGraph != null) {
            int n = CurrentMeter.copyHistory(currentHistory);
            curGraph.setData(currentHistory, n);
        }

        tvUpdate.setText("更新于 " + timeFormat.format(new Date()) + " · 每秒刷新");
    }

    // ---------------- 电池体检 ----------------

    private void generateReport() {
        BatteryReport.Snapshot snap = new BatteryReport.Snapshot();
        snap.level = lastLevel;
        snap.charging = charging;
        snap.plugged = lastPlugged;
        snap.currentMa = lastCurrentMa;
        snap.voltageMv = voltageMv;
        snap.tempC = lastTempC;
        snap.chargingMs = sessionTimer.chargingElapsedMs();
        snap.usageMs = sessionTimer.usageElapsedMs();
        snap.histCount = CurrentMeter.copyHistory(currentHistory);
        snap.hist = currentHistory;
        snap.capacityMah = BatteryReport.estimateCapacityMah(this, batteryManager, lastLevel);
        snap.model = Build.MANUFACTURER + " " + Build.MODEL;
        snap.android = Build.VERSION.RELEASE;

        lastReport = BatteryReport.build(snap);
        tvReport.setText(lastReport);
        tvReport.setTextColor(0xFFE6E8EB);
        btnShareReport.setAlpha(1f);
    }

    private void shareReport() {
        if (lastReport == null) {
            generateReport();
        }
        ShareUtil.share(this, "电池体检报告", BatteryReport.shareText(lastReport));
    }

    private String statusText(int status, int plugged) {
        if (status == BatteryManager.BATTERY_STATUS_FULL) return "已充满";
        if (status == BatteryManager.BATTERY_STATUS_CHARGING) {
            switch (plugged) {
                case BatteryManager.BATTERY_PLUGGED_USB: return "USB 充电中";
                case BatteryManager.BATTERY_PLUGGED_AC: return "充电器充电中";
                case BatteryManager.BATTERY_PLUGGED_WIRELESS: return "无线充电中";
                default: return "充电中";
            }
        }
        if (status == BatteryManager.BATTERY_STATUS_DISCHARGING) return "放电中（未插电）";
        if (status == BatteryManager.BATTERY_STATUS_NOT_CHARGING) return "已插电，未充电";
        return "状态未知";
    }
}