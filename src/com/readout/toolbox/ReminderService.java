package com.readout.toolbox;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;

import java.util.Locale;

/**
 * 提醒服务：番茄钟倒计时 + 久坐提醒 + 喝水提醒。
 * 用前台服务保活，倒计时退出 App 也继续走。
 */
public class ReminderService extends Service {

    public static final String ACTION_POMODORO_START = "com.readout.toolbox.POMODORO_START";
    public static final String ACTION_POMODORO_STOP = "com.readout.toolbox.POMODORO_STOP";
    public static final String EXTRA_MINUTES = "minutes";

    private static final String CHANNEL_ONGOING = "reminder_ongoing";
    private static final String CHANNEL_ALERT = "reminder_alert";
    private static final int NOTIFY_ONGOING = 3001;
    private static final int NOTIFY_ALERT = 3002;

    public static volatile long remainingMs = 0;
    public static volatile boolean pomodoroRunning = false;

    private long endAt = 0;
    private long lastSittingAt = 0;
    private long lastWaterAt = 0;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable loop = new Runnable() {
        @Override
        public void run() {
            tick();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("app_settings", MODE_PRIVATE);
        startForegroundSafely();
        lastSittingAt = SystemClock.elapsedRealtime();
        lastWaterAt = SystemClock.elapsedRealtime();
        handler.post(loop);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            if (ACTION_POMODORO_START.equals(action)) {
                int minutes = intent.getIntExtra(EXTRA_MINUTES, 25);
                endAt = SystemClock.elapsedRealtime() + minutes * 60_000L;
                pomodoroRunning = true;
                remainingMs = endAt - SystemClock.elapsedRealtime();
            } else if (ACTION_POMODORO_STOP.equals(action)) {
                endAt = 0;
                pomodoroRunning = false;
                remainingMs = 0;
            }
        }
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(loop);
        pomodoroRunning = false;
        remainingMs = 0;
        stopForeground(true);
    }

    private void tick() {
        // 番茄钟
        if (pomodoroRunning) {
            long left = endAt - SystemClock.elapsedRealtime();
            if (left <= 0) {
                pomodoroRunning = false;
                remainingMs = 0;
                endAt = 0;
                notifyAlert("专注结束", "25 分钟到了，起来活动一下");
            } else {
                remainingMs = left;
            }
        }

        // 久坐 / 喝水
        long now = SystemClock.elapsedRealtime();
        if (prefs.getBoolean("alert_sitting", false) && now - lastSittingAt >= 45 * 60_000L) {
            lastSittingAt = now;
            notifyAlert("该起来了", "坐了 45 分钟，起来活动两分钟");
        }
        if (prefs.getBoolean("alert_water", false) && now - lastWaterAt >= 60 * 60_000L) {
            lastWaterAt = now;
            notifyAlert("喝点水", "一小时了，补充点水分");
        }

        // 两个提醒都关了、也没有倒计时，就自己退场
        boolean sitting = prefs.getBoolean("alert_sitting", false);
        boolean water = prefs.getBoolean("alert_water", false);
        if (!sitting && !water && !pomodoroRunning) {
            stopSelf();
        }
    }

    private void startForegroundSafely() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ONGOING, "提醒服务", NotificationManager.IMPORTANCE_MIN);
            channel.setShowBadge(false);
            nm.createNotificationChannel(channel);
            NotificationChannel alerts = new NotificationChannel(
                    CHANNEL_ALERT, "提醒", NotificationManager.IMPORTANCE_DEFAULT);
            alerts.enableVibration(true);
            nm.createNotificationChannel(alerts);
        }

        PendingIntent contentIntent = PendingIntent.getActivity(
                this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ONGOING)
                : new Notification.Builder(this);

        Notification n = builder
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("读数工具箱 · 提醒服务")
                .setContentText("番茄钟与健康提醒在后台运行")
                .setOngoing(true)
                .setPriority(Notification.PRIORITY_MIN)
                .setContentIntent(contentIntent)
                .build();

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFY_ONGOING, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFY_ONGOING, n);
        }
    }

    private void notifyAlert(String title, String text) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        PendingIntent contentIntent = PendingIntent.getActivity(
                this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ALERT)
                : new Notification.Builder(this);

        nm.notify(NOTIFY_ALERT, builder
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .setDefaults(Notification.DEFAULT_VIBRATE)
                .setContentIntent(contentIntent)
                .build());
    }

    /** 界面用：把剩余毫秒格式化成 mm:ss */
    public static String remainingText() {
        long ms = remainingMs;
        if (ms <= 0) {
            return "00:00";
        }
        long totalSec = ms / 1000;
        return String.format(Locale.US, "%02d:%02d", totalSec / 60, totalSec % 60);
    }
}