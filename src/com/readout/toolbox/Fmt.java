package com.readout.toolbox;

import java.util.Locale;

/** 数值格式化小工具 */
public final class Fmt {

    private Fmt() {
    }

    /** 带符号的电流：>=1000mA 自动换成 A，看起来更干净 */
    public static String current(float milliAmp) {
        if (Math.abs(milliAmp) >= 1000f) {
            return String.format(Locale.US, "%.2f A", milliAmp / 1000f);
        }
        return String.format(Locale.US, "%.0f mA", milliAmp);
    }

    /** 不带符号的电流（悬浮窗用） */
    public static String currentAbs(float milliAmp) {
        return current(Math.abs(milliAmp));
    }

    /** 毫秒 → 时:分:秒 */
    public static String duration(long ms) {
        if (ms < 0) {
            ms = 0;
        }
        long totalSeconds = ms / 1000;
        long h = totalSeconds / 3600;
        long m = (totalSeconds % 3600) / 60;
        long s = totalSeconds % 60;
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s);
    }
}