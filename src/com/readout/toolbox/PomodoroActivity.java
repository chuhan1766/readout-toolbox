package com.readout.toolbox;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 番茄钟：25 分钟专注 / 5 分钟休息，倒计时结束通知 */
public class PomodoroActivity extends Activity {

    private TextView tvTime, tvState;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable refresher = new Runnable() {
        @Override
        public void run() {
            update();
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = Ui.column(this);
        root.addView(Ui.header(this, "番茄钟"));

        LinearLayout card = Ui.card(this);
        tvTime = Ui.mono(this, "00:00", 64, Ui.ACCENT, true);
        tvTime.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        tvTime.setGravity(android.view.Gravity.CENTER);
        card.addView(tvTime);

        tvState = Ui.tv(this, "未开始", 13, Ui.LABEL);
        tvState.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        tvState.setGravity(android.view.Gravity.CENTER);
        Ui.topMargin(this, tvState, 4);
        card.addView(tvState);
        root.addView(card);

        LinearLayout buttons = Ui.card(this);
        Button focus = new Button(this);
        focus.setText("开始 25 分钟专注");
        focus.setAllCaps(false);
        focus.setOnClickListener(v -> start(25));
        buttons.addView(focus);

        Button rest = new Button(this);
        rest.setText("开始 5 分钟休息");
        rest.setAllCaps(false);
        Ui.topMargin(this, rest, 8);
        rest.setOnClickListener(v -> start(5));
        buttons.addView(rest);

        Button stop = new Button(this);
        stop.setText("停止");
        stop.setAllCaps(false);
        Ui.topMargin(this, stop, 8);
        stop.setOnClickListener(v -> stopTimer());
        buttons.addView(stop);
        root.addView(buttons);

        LinearLayout note = Ui.card(this);
        note.addView(Ui.tv(this, "倒计时由后台服务执行，退出 App 也会继续，结束时弹通知并震动。",
                11, Ui.DIM));
        root.addView(note);

        setContentView(Ui.page(this, root));
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(refresher);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refresher);
    }

    private void start(int minutes) {
        Intent intent = new Intent(this, ReminderService.class);
        intent.setAction(ReminderService.ACTION_POMODORO_START);
        intent.putExtra(ReminderService.EXTRA_MINUTES, minutes);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
    }

    private void stopTimer() {
        Intent intent = new Intent(this, ReminderService.class);
        intent.setAction(ReminderService.ACTION_POMODORO_STOP);
        startService(intent);
        update();
    }

    private void update() {
        boolean running = ReminderService.pomodoroRunning;
        tvTime.setText(ReminderService.remainingText());
        tvState.setText(running ? "专注中…" : "未开始");
        tvState.setTextColor(running ? Ui.GREEN : Ui.LABEL);
    }
}