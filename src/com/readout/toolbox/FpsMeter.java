package com.readout.toolbox;

import android.os.SystemClock;
import android.view.Choreographer;

import java.util.ArrayList;
import java.util.List;

/**
 * 简易帧率采样器：靠 Choreographer 每收到一次 vsync 回调计一帧，
 * 每满 1 秒算一个 FPS 样本，并保留最近 120 个样本给折线图用。
 *
 * 注意：这是"系统合成节拍"的近似值（我们这条线程能跟上多少次刷新），
 * 不是别的 App（游戏）内部的真实渲染帧率——那个非 root 拿不到。
 */
public class FpsMeter implements Choreographer.FrameCallback {

    public interface Listener {
        void onFps(int fps);
    }

    public static final int HISTORY_SIZE = 120;

    /** 低于这个值算一次掉帧样本 */
    public static final int DROP_FPS_THRESHOLD = 45;

    private int dropCount = 0;

    public int getDropCount() {
        return dropCount;
    }

    private static FpsMeter sInstance;

    /** 必须在主线程调用 */
    public static FpsMeter get() {
        if (sInstance == null) {
            sInstance = new FpsMeter();
        }
        return sInstance;
    }

    private final Choreographer choreographer;
    private final List<Listener> listeners = new ArrayList<>();
    private final List<Object> consumers = new ArrayList<>();
    private final int[] history = new int[HISTORY_SIZE];

    private int historyCount = 0;
    private int historyHead = 0;
    private boolean running = false;
    private long frames = 0;
    private long windowStart = 0;
    private int currentFps = 0;

    private FpsMeter() {
        choreographer = Choreographer.getInstance();
    }

    public void addConsumer(Object consumer) {
        if (!consumers.contains(consumer)) {
            consumers.add(consumer);
        }
        if (!running) {
            start();
        }
    }

    public void removeConsumer(Object consumer) {
        consumers.remove(consumer);
        if (consumers.isEmpty()) {
            stop();
        }
    }

    public void addListener(Listener listener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    public int getCurrentFps() {
        return currentFps;
    }

    /** 把历史样本按时间顺序（旧 → 新）拷进 out，返回实际样本数 */
    public int copyHistory(int[] out) {
        int n = Math.min(historyCount, out.length);
        int start = (historyHead - n + HISTORY_SIZE * 2) % HISTORY_SIZE;
        System.arraycopy(history, start, out, 0, Math.min(n, HISTORY_SIZE - start));
        if (start + n > HISTORY_SIZE) {
            System.arraycopy(history, 0, out, HISTORY_SIZE - start, start + n - HISTORY_SIZE);
        }
        return n;
    }

    private void start() {
        running = true;
        frames = 0;
        windowStart = SystemClock.uptimeMillis();
        choreographer.postFrameCallback(this);
    }

    private void stop() {
        running = false;
        choreographer.removeFrameCallback(this);
        currentFps = 0;
        historyCount = 0;
        historyHead = 0;
        dropCount = 0;
        for (Listener l : new ArrayList<>(listeners)) {
            l.onFps(0);
        }
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!running) {
            return;
        }
        frames++;
        long now = SystemClock.uptimeMillis();
        long elapsed = now - windowStart;
        if (elapsed >= 1000) {
            int fps = (int) Math.round(frames * 1000.0 / elapsed);
            currentFps = fps;
            if (fps > 0 && fps < DROP_FPS_THRESHOLD) {
                dropCount++;
            }
            history[historyHead] = fps;
            historyHead = (historyHead + 1) % HISTORY_SIZE;
            if (historyCount < HISTORY_SIZE) {
                historyCount++;
            }
            frames = 0;
            windowStart = now;
            for (Listener l : new ArrayList<>(listeners)) {
                l.onFps(fps);
            }
        }
        choreographer.postFrameCallback(this);
    }
}