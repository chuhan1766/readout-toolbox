package com.readout.toolbox;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/**
 * 噪音计：录一段麦克风数据算 RMS，换算成分贝。
 * 没有专业校准，数值只能当“相对大小”参考。
 */
public class NoiseActivity extends Activity {

    private TextView tvNow, tvPeak, tvAvg, tvHint;
    private AudioRecord recorder;
    private volatile boolean running = false;
    private Thread worker;
    private double peak = 0;
    private double sum = 0;
    private int samples = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = Ui.column(this);
        root.addView(Ui.header(this, "噪音计"));

        LinearLayout card = Ui.card(this);
        tvNow = Ui.mono(this, "--", 52, Ui.ACCENT, true);
        card.addView(tvNow);
        card.addView(Ui.tv(this, "dB（估算）", 12, Ui.LABEL));

        tvPeak = Ui.tv(this, "--", 15, Ui.TITLE);
        card.addView(Ui.kvRow(this, "峰值", tvPeak));
        tvAvg = Ui.tv(this, "--", 15, Ui.TITLE);
        card.addView(Ui.kvRow(this, "平均", tvAvg));
        root.addView(card);

        LinearLayout note = Ui.card(this);
        tvHint = Ui.tv(this, "数值来自麦克风 RMS 换算，未经声级计校准，只适合比较“安静 / 吵”的相对变化。",
                11, Ui.DIM);
        note.addView(tvHint);
        root.addView(note);

        setContentView(Ui.page(this, root));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        } else {
            startMeter();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startMeter();
            } else {
                Toast.makeText(this, "没有麦克风权限，测不了", Toast.LENGTH_LONG).show();
                finish();
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopMeter();
    }

    private void startMeter() {
        if (running) {
            return;
        }
        int sampleRate = 16000;
        int minBuf = AudioRecord.getMinBufferSize(sampleRate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        int bufSize = Math.max(minBuf, 4096);
        try {
            recorder = new AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufSize);
        } catch (Exception e) {
            tvHint.setText("麦克风打不开：" + e.getMessage());
            return;
        }
        if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
            tvHint.setText("麦克风初始化失败");
            return;
        }
        recorder.startRecording();
        running = true;
        peak = 0;
        sum = 0;
        samples = 0;

        worker = new Thread(() -> {
            short[] buf = new short[1024];
            while (running) {
                int len = recorder.read(buf, 0, buf.length);
                if (len > 0) {
                    double acc = 0;
                    for (int i = 0; i < len; i++) {
                        acc += (double) buf[i] * buf[i];
                    }
                    double rms = Math.sqrt(acc / len);
                    double db = 20 * Math.log10(Math.max(rms, 1) / 32767.0) + 100;
                    updateDb(db);
                }
            }
        }, "noise-meter");
        worker.start();
    }

    private void updateDb(double db) {
        runOnUiThread(() -> {
            if (isFinishing()) {
                return;
            }
            tvNow.setText(String.format(Locale.US, "%.0f", db));
            if (db > peak) {
                peak = db;
                tvPeak.setText(String.format(Locale.US, "%.0f dB", peak));
            }
            sum += db;
            samples++;
            tvAvg.setText(String.format(Locale.US, "%.0f dB", sum / Math.max(samples, 1)));
        });
    }

    private void stopMeter() {
        running = false;
        if (worker != null) {
            try {
                worker.interrupt();
            } catch (Exception ignored) {
            }
            worker = null;
        }
        if (recorder != null) {
            try {
                recorder.stop();
            } catch (Exception ignored) {
            }
            try {
                recorder.release();
            } catch (Exception ignored) {
            }
            recorder = null;
        }
    }
}