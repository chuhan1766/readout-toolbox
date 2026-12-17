package com.readout.toolbox;

/**
 * 电流历史环形缓冲：Activity 和悬浮窗都会往里塞样本，
 * 所以只开悬浮窗的时候曲线也在累积。
 */
public final class CurrentMeter {

    public static final int HISTORY_SIZE = 120;

    private static final int[] history = new int[HISTORY_SIZE];
    private static int count = 0;
    private static int head = 0;
    private static long lastPush = 0;

    private CurrentMeter() {
    }

    /** 单位 mA，内部取绝对值 */
    public static synchronized void push(float milliAmp) {
        long now = System.currentTimeMillis();
        // 同一秒内多次推送只保留一次，避免曲线上出现重复平台
        if (now - lastPush < 900 && count > 0) {
            return;
        }
        lastPush = now;
        history[head] = (int) Math.abs(milliAmp);
        head = (head + 1) % HISTORY_SIZE;
        if (count < HISTORY_SIZE) {
            count++;
        }
    }

    /** 旧 → 新，返回实际样本数 */
    public static synchronized int copyHistory(int[] out) {
        int n = Math.min(count, out.length);
        int start = (head - n + HISTORY_SIZE * 2) % HISTORY_SIZE;
        int firstPart = Math.min(n, HISTORY_SIZE - start);
        System.arraycopy(history, start, out, 0, firstPart);
        if (firstPart < n) {
            System.arraycopy(history, 0, out, firstPart, n - firstPart);
        }
        return n;
    }
}