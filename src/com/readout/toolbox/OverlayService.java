package com.readout.toolbox;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.TrafficStats;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/**
 * 前台服务：悬浮窗（电流 / 帧率 / 温度 / 网速，轻点切换），
 * 同时负责掉帧提醒、充满与低电提醒。
 */
public class OverlayService extends Service implements FpsMeter.Listener {

    public static final String ACTION_SHOW = "com.readout.toolbox.action.SHOW";
    public static final String ACTION_HIDE = "com.readout.toolbox.action.HIDE";

    private static final String CHANNEL_ID = "overlay_status";
    private static final String ALERT_CHANNEL_ID = "alerts";
    private static final int NOTIFY_ID = 1001;
    private static final int ALERT_ID = 2001;
    private static final long DROP_ALERT_COOLDOWN_MS = 60_000L;

    private static final int MODE_CURRENT = 0;   // 电流 + 帧率温度
    private static final int MODE_NET = 1;       // 网速
    private static final int MODE_TEMP = 2;      // 温度 + 帧率
    private static final int MODE_MINIMAL = 3;   // 只显示电流
    private static final String[] MODE_NAMES = {"电流 + 帧率", "网速", "温度 + 帧率", "仅电流"};

    public static volatile boolean running = false;

    private WindowManager windowManager;
    private View overlayView;
    private WindowManager.LayoutParams params;
    private LinearLayout secondRow;
    private TextView tvCurrentLine;
    private TextView tvFpsLine;
    private TextView tvTempLine;
    private BatteryManager batteryManager;
    private SharedPreferences prefs;
    private boolean receiverRegistered = false;

    private int mode = MODE_CURRENT;
    private int tempTenth = Integer.MIN_VALUE;
    private int percent = -1;
    private boolean charging = false;
    private boolean fullNotified = false;
    private boolean lowNotified = false;
    private int dropStreak = 0;
    private long lastDropAlertAt = 0;

    private long lastRx = -1, lastTx = -1, lastTrafficTime = 0;
    private float downSpeed = 0f, upSpeed = 0f;
    private int lastFps = -1;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable batteryTick = new Runnable() {
        @Override
        public void run() {
            sample();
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

            tempTenth = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);

            int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (level >= 0 && scale > 0) {
                percent = level * 100 / scale;
            }

            checkBatteryAlerts(status);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        batteryManager = (BatteryManager) getSystemService(BATTERY_SERVICE);
        prefs = getSharedPreferences("overlay_state", MODE_PRIVATE);
        mode = prefs.getInt("overlay_mode", MODE_CURRENT);
        running = true;
        showNotification();
        FpsMeter.get().addConsumer(this);
        FpsMeter.get().addListener(this);

        if (!receiverRegistered) {
            registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            receiverRegistered = true;
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_HIDE.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "没有悬浮窗权限，请先在设置里开启", Toast.LENGTH_SHORT).show();
            stopSelf();
            return START_NOT_STICKY;
        }

        if (overlayView == null) {
            addOverlay();
        }
        handler.removeCallbacks(batteryTick);
        handler.post(batteryTick);
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onFps(int fps) {
        lastFps = fps;
        if (tvFpsLine != null) {
            tvFpsLine.setText(fps > 0 ? String.format(Locale.US, "%d FPS", fps) : "-- FPS");
        }
        render();

        if (fps > 0 && fps < FpsMeter.DROP_FPS_THRESHOLD) {
            dropStreak++;
        } else {
            dropStreak = 0;
        }

        boolean alertEnabled = getSharedPreferences("app_settings", MODE_PRIVATE)
                .getBoolean("alert_drop", true);
        long now = System.currentTimeMillis();
        if (alertEnabled && dropStreak >= 3 && now - lastDropAlertAt > DROP_ALERT_COOLDOWN_MS) {
            dropStreak = 0;
            lastDropAlertAt = now;
            notifyAlert("帧率掉到 " + fps + " FPS",
                    "连续 3 秒低于 " + FpsMeter.DROP_FPS_THRESHOLD + " FPS，可能有点卡了");
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        running = false;
        handler.removeCallbacks(batteryTick);
        if (receiverRegistered) {
            unregisterReceiver(batteryReceiver);
            receiverRegistered = false;
        }
        FpsMeter.get().removeListener(this);
        FpsMeter.get().removeConsumer(this);
        removeOverlay();
        stopForeground(true);
    }

    // ---------------- 悬浮窗 ----------------

    private void addOverlay() {
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xD90E1116);
        bg.setCornerRadius(dp(18));
        bg.setStroke(Math.max(1, (int) dp(1)), 0x402B3644);
        box.setBackground(bg);
        box.setPadding((int) dp(18), (int) dp(11), (int) dp(18), (int) dp(11));

        tvCurrentLine = new TextView(this);
        tvCurrentLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tvCurrentLine.setTextColor(Color.WHITE);
        tvCurrentLine.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tvCurrentLine.setText("--");

        secondRow = new LinearLayout(this);
        secondRow.setOrientation(LinearLayout.HORIZONTAL);
        secondRow.setGravity(Gravity.BOTTOM);
        secondRow.setPadding(0, (int) dp(3), 0, 0);

        tvFpsLine = new TextView(this);
        tvFpsLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        tvFpsLine.setTextColor(0xFF60A5FA);
        tvFpsLine.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tvFpsLine.setText("-- FPS");

        tvTempLine = new TextView(this);
        tvTempLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvTempLine.setTextColor(0xFFFBBF24);
        tvTempLine.setTypeface(Typeface.MONOSPACE);
        tvTempLine.setPadding((int) dp(12), 0, 0, (int) dp(2));
        tvTempLine.setText("--℃");

        secondRow.addView(tvFpsLine);
        secondRow.addView(tvTempLine);

        box.addView(tvCurrentLine);
        box.addView(secondRow);

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                android.graphics.PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = prefs.getInt("overlay_x", (int) dp(16));
        params.y = prefs.getInt("overlay_y", (int) dp(120));

        box.setOnTouchListener(new View.OnTouchListener() {
            private int startX, startY;
            private float downX, downY;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = params.x;
                        startY = params.y;
                        downX = event.getRawX();
                        downY = event.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = event.getRawX() - downX;
                        float dy = event.getRawY() - downY;
                        if (Math.abs(dx) > dp(6) || Math.abs(dy) > dp(6)) {
                            moved = true;
                        }
                        params.x = startX + (int) dx;
                        params.y = startY + (int) dy;
                        if (overlayView != null && overlayView.getParent() != null) {
                            windowManager.updateViewLayout(overlayView, params);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        prefs.edit()
                                .putInt("overlay_x", params.x)
                                .putInt("overlay_y", params.y)
                                .apply();
                        if (!moved) {
                            cycleMode();
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        prefs.edit()
                                .putInt("overlay_x", params.x)
                                .putInt("overlay_y", params.y)
                                .apply();
                        return true;
                    default:
                        return false;
                }
            }
        });

        overlayView = box;
        try {
            windowManager.addView(overlayView, params);
            render();
        } catch (Exception e) {
            overlayView = null;
            Toast.makeText(this, "悬浮窗添加失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
            stopSelf();
        }
    }

    private void removeOverlay() {
        if (overlayView != null && windowManager != null) {
            try {
                windowManager.removeView(overlayView);
            } catch (Exception ignored) {
            }
        }
        overlayView = null;
    }

    private void cycleMode() {
        mode = (mode + 1) % MODE_NAMES.length;
        prefs.edit().putInt("overlay_mode", mode).apply();
        render();
        Toast.makeText(this, "悬浮窗：" + MODE_NAMES[mode], Toast.LENGTH_SHORT).show();
    }

    /** 每秒采一次电流与网速 */
    private void sample() {
        if (tvCurrentLine == null) {
            return;
        }

        int microAmp = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        if (microAmp != Integer.MIN_VALUE) {
            float milliAmp = microAmp / 1000f;
            CurrentMeter.push(milliAmp);
        }

        long rx = TrafficStats.getTotalRxBytes();
        long tx = TrafficStats.getTotalTxBytes();
        long now = System.currentTimeMillis();
        if (rx >= 0 && tx >= 0) {
            if (lastTrafficTime > 0) {
                long dt = now - lastTrafficTime;
                if (dt > 0) {
                    downSpeed = (rx - lastRx) * 1000f / dt;
                    upSpeed = (tx - lastTx) * 1000f / dt;
                }
            }
            lastRx = rx;
            lastTx = tx;
            lastTrafficTime = now;
        }

        render();
    }

    private void render() {
        if (tvCurrentLine == null) {
            return;
        }

        int microAmp = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        String currentText;
        boolean flowingIn = false;
        if (microAmp == Integer.MIN_VALUE) {
            currentText = "电流不支持";
        } else {
            float milliAmp = microAmp / 1000f;
            flowingIn = milliAmp < 0;
            currentText = (isCharging() ? "充 " : "放 ") + Fmt.currentAbs(milliAmp);
        }
        tvTempLine.setText(tempTenth == Integer.MIN_VALUE
                ? "--℃" : String.format(Locale.US, "%.1f℃", tempTenth / 10f));

        switch (mode) {
            case MODE_NET:
                tvCurrentLine.setText("↓ " + speed(downSpeed));
                tvCurrentLine.setTextColor(0xFF60A5FA);
                tvFpsLine.setText("↑ " + speed(upSpeed));
                tvFpsLine.setTextColor(0xFF4ADE80);
                tvTempLine.setVisibility(View.GONE);
                secondRow.setVisibility(View.VISIBLE);
                break;
            case MODE_TEMP:
                tvCurrentLine.setText(tempTenth == Integer.MIN_VALUE
                        ? "温度 --" : String.format(Locale.US, "%.1f℃", tempTenth / 10f));
                tvCurrentLine.setTextColor(0xFFFBBF24);
                tvFpsLine.setText(lastFps > 0 ? lastFps + " FPS" : "-- FPS");
                tvFpsLine.setTextColor(0xFF60A5FA);
                tvTempLine.setVisibility(View.GONE);
                secondRow.setVisibility(View.VISIBLE);
                break;
            case MODE_MINIMAL:
                tvCurrentLine.setText(currentText);
                tvCurrentLine.setTextColor(isCharging() ? 0xFF4ADE80 : Color.WHITE);
                secondRow.setVisibility(View.GONE);
                break;
            case MODE_CURRENT:
            default:
                tvCurrentLine.setText(currentText);
                tvCurrentLine.setTextColor(isCharging() ? 0xFF4ADE80 : Color.WHITE);
                tvFpsLine.setText(lastFps > 0 ? lastFps + " FPS" : "-- FPS");
                tvFpsLine.setTextColor(0xFF60A5FA);
                tvTempLine.setVisibility(View.VISIBLE);
                secondRow.setVisibility(View.VISIBLE);
                break;
        }
    }

    private String speed(float bytesPerSec) {
        if (bytesPerSec >= 1024f * 1024f) {
            return String.format(Locale.US, "%.1fM/s", bytesPerSec / 1048576f);
        }
        if (bytesPerSec >= 1024f) {
            return String.format(Locale.US, "%.0fK/s", bytesPerSec / 1024f);
        }
        return String.format(Locale.US, "%.0fB/s", bytesPerSec);
    }

    private boolean isCharging() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return charging || batteryManager.isCharging();
        }
        return charging;
    }

    // ---------------- 提醒 ----------------

    private void checkBatteryAlerts(int status) {
        if (status == BatteryManager.BATTERY_STATUS_FULL) {
            if (!fullNotified) {
                fullNotified = true;
                lowNotified = false;
                notifyAlert("电池已充满", "现在拔掉充电器对电池更友好");
            }
            return;
        }
        if (!charging) {
            fullNotified = false;
            if (percent >= 0 && percent <= 20 && !lowNotified) {
                lowNotified = true;
                notifyAlert("电量只剩 " + percent + "%", "该插上充电器了");
            }
        } else {
            lowNotified = false;
        }
    }

    private void notifyAlert(String title, String text) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    ALERT_CHANNEL_ID, "提醒", NotificationManager.IMPORTANCE_DEFAULT);
            channel.enableVibration(true);
            nm.createNotificationChannel(channel);
        }

        PendingIntent contentIntent = PendingIntent.getActivity(
                this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, ALERT_CHANNEL_ID)
                : new Notification.Builder(this);

        nm.notify(ALERT_ID, builder
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .setDefaults(Notification.DEFAULT_VIBRATE)
                .setContentIntent(contentIntent)
                .build());
    }

    // ---------------- 常驻通知 ----------------

    private void showNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "悬浮窗状态", NotificationManager.IMPORTANCE_MIN);
            channel.setShowBadge(false);
            nm.createNotificationChannel(channel);
        }

        PendingIntent contentIntent = PendingIntent.getActivity(
                this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        Notification notification = builder
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("读数工具箱 · 悬浮窗运行中")
                .setContentText("轻点悬浮条可切换电流 / 帧率 / 温度 / 网速")
                .setOngoing(true)
                .setPriority(Notification.PRIORITY_MIN)
                .setContentIntent(contentIntent)
                .build();

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFY_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFY_ID, notification);
        }
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}