package com.readout.toolbox;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 充电 / 使用时长统计。
 * 时间点存在 SharedPreferences 里，杀进程、重开 App 都不会清零；
 * 因为用的是系统墙钟时间，跨重启也还能延续。
 */
public class SessionTimer {

    private static final String PREF = "session_state";
    private static final String K_CHARGING_SINCE = "charging_since";
    private static final String K_UNPLUGGED_SINCE = "unplugged_since";

    private final SharedPreferences prefs;
    private long chargingSince;
    private long unpluggedSince;
    private boolean charging;
    private boolean initialized = false;

    public SessionTimer(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
        chargingSince = prefs.getLong(K_CHARGING_SINCE, 0);
        unpluggedSince = prefs.getLong(K_UNPLUGGED_SINCE, 0);
    }

    /** 每次拿到电池状态时调用 */
    public void update(boolean isCharging) {
        long now = System.currentTimeMillis();

        if (!initialized) {
            initialized = true;
            charging = isCharging;
            if (isCharging) {
                if (chargingSince <= 0) {
                    chargingSince = now;
                }
            } else {
                chargingSince = 0;
                if (unpluggedSince <= 0) {
                    unpluggedSince = now;
                }
            }
            save();
            return;
        }

        if (isCharging != charging) {
            charging = isCharging;
            if (isCharging) {
                chargingSince = now;
            } else {
                chargingSince = 0;
                unpluggedSince = now;
            }
            save();
        }
    }

    public boolean isCharging() {
        return charging;
    }

    /** 本次充电已持续毫秒数；未充电返回 -1 */
    public long chargingElapsedMs() {
        return chargingSince <= 0 ? -1 : System.currentTimeMillis() - chargingSince;
    }

    /** 本次使用（上次拔电到现在）毫秒数；充电中返回 -1 */
    public long usageElapsedMs() {
        if (chargingSince > 0 || unpluggedSince <= 0) {
            return -1;
        }
        return System.currentTimeMillis() - unpluggedSince;
    }

    /** 本次充电已持续多久；未充电返回“未充电” */
    public String chargingDurationText() {
        if (chargingSince <= 0) {
            return "未充电";
        }
        return Fmt.duration(System.currentTimeMillis() - chargingSince);
    }

    /** 本次使用（上次拔电到现在）多久；充电中显示“已插电” */
    public String usageDurationText() {
        if (chargingSince > 0) {
            return "已插电";
        }
        if (unpluggedSince <= 0) {
            return "--";
        }
        return Fmt.duration(System.currentTimeMillis() - unpluggedSince);
    }

    private void save() {
        prefs.edit()
                .putLong(K_CHARGING_SINCE, chargingSince)
                .putLong(K_UNPLUGGED_SINCE, unpluggedSince)
                .apply();
    }
}