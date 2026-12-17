package com.readout.toolbox;

import android.app.Activity;
import android.net.TrafficStats;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/** 实时网速 + 延迟 */
public class NetSpeedActivity extends Activity {

    private TextView tvDown, tvUp, tvPin, tvPeak, tvTotal;
    private long lastRx = -1, lastTx = -1, lastTime = 0;
    private float peakDown = 0f;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            sample();
            handler.postDelayed(this, 1000);
        }
    };

    private final Runnable pinger = new Runnable() {
        @Override
        public void run() {
            new Thread(() -> {
                long cost = Net.ping();
                final boolean ok = cost >= 0;
                final String text = ok ? cost + " ms" : "超时";
                runOnUiThread(() -> {
                    if (!isFinishing()) {
                        tvPin.setText(text);
                        tvPin.setTextColor(ok ? Ui.GREEN : 0xFFF87171);
                    }
                });
            }).start();
            handler.postDelayed(this, 3000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = Ui.column(this);
        root.addView(Ui.header(this, "实时网速"));

        LinearLayout card = Ui.card(this);
        card.addView(Ui.tv(this, "下载", 13, Ui.LABEL));
        tvDown = Ui.mono(this, "--", 32, Ui.ACCENT, true);
        card.addView(tvDown);

        TextView upLabel = Ui.tv(this, "上传", 13, Ui.LABEL);
        Ui.topMargin(this, upLabel, 12);
        card.addView(upLabel);
        tvUp = Ui.mono(this, "--", 24, Ui.GREEN, true);
        card.addView(tvUp);

        tvPeak = Ui.tv(this, "--", 15, Ui.TITLE);
        card.addView(Ui.kvRow(this, "本次峰值下载", tvPeak));

        tvPin = Ui.tv(this, "--", 15, Ui.TITLE);
        card.addView(Ui.kvRow(this, "延迟（TCP 握手）", tvPin));

        tvTotal = Ui.tv(this, "--", 15, Ui.TITLE);
        card.addView(Ui.kvRow(this, "开机以来总流量", tvTotal));

        root.addView(card);

        LinearLayout note = Ui.card(this);
        note.addView(Ui.tv(this, "说明", 13, Ui.LABEL));
        TextView t = Ui.tv(this, "速度按整机流量差值计算，反映的是全设备的上传下载，分不出是哪个应用在用。",
                11, Ui.DIM);
        Ui.topMargin(this, t, 6);
        note.addView(t);
        root.addView(note);

        setContentView(Ui.page(this, root));
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(ticker);
        handler.post(pinger);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
        handler.removeCallbacks(pinger);
    }

    private void sample() {
        long rx = TrafficStats.getTotalRxBytes();
        long tx = TrafficStats.getTotalTxBytes();
        if (rx < 0 || tx < 0) {
            tvDown.setText("不支持");
            return;
        }
        long now = System.currentTimeMillis();
        if (lastTime > 0) {
            long dt = now - lastTime;
            if (dt > 0) {
                float down = (rx - lastRx) * 1000f / dt;
                float up = (tx - lastTx) * 1000f / dt;
                tvDown.setText(speed(down));
                tvUp.setText(speed(up));
                if (down > peakDown) {
                    peakDown = down;
                    tvPeak.setText(speed(peakDown));
                }
            }
        }
        lastRx = rx;
        lastTx = tx;
        lastTime = now;
        tvTotal.setText(size(rx + tx));
    }

    private String speed(float bytesPerSec) {
        if (bytesPerSec >= 1024f * 1024f) {
            return String.format(Locale.US, "%.1f MB/s", bytesPerSec / 1024f / 1024f);
        }
        if (bytesPerSec >= 1024f) {
            return String.format(Locale.US, "%.0f KB/s", bytesPerSec / 1024f);
        }
        return String.format(Locale.US, "%.0f B/s", bytesPerSec);
    }

    private String size(long bytes) {
        if (bytes >= 1024L * 1024L * 1024L) {
            return String.format(Locale.US, "%.2f GB", bytes / 1073741824f);
        }
        if (bytes >= 1024L * 1024L) {
            return String.format(Locale.US, "%.1f MB", bytes / 1048576f);
        }
        if (bytes >= 1024L) {
            return String.format(Locale.US, "%.0f KB", bytes / 1024f);
        }
        return bytes + " B";
    }
}