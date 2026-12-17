package com.readout.toolbox;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/** 指南针 + 水平仪 */
public class CompassActivity extends Activity implements SensorEventListener {

    private SensorManager sensorManager;
    private CompassView compassView;
    private TextView tvDegree, tvPitch, tvRoll;
    private final float[] rotMatrix = new float[9];
    private final float[] orientation = new float[3];
    private final float[] gravity = new float[3];
    private final float[] magnetic = new float[3];
    private boolean hasGravity, hasMagnetic, hasRotation;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = Ui.column(this);
        root.addView(Ui.header(this, "指南针"));

        LinearLayout card = Ui.card(this);
        compassView = new CompassView(this);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 280));
        cp.topMargin = Ui.dp(this, 4);
        compassView.setLayoutParams(cp);
        card.addView(compassView);

        tvDegree = Ui.mono(this, "0°", 26, Ui.TITLE, true);
        tvDegree.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        tvDegree.setGravity(android.view.Gravity.CENTER);
        Ui.topMargin(this, tvDegree, 8);
        card.addView(tvDegree);
        root.addView(card);

        LinearLayout levelCard = Ui.card(this);
        tvPitch = Ui.tv(this, "--", 15, Ui.TITLE);
        levelCard.addView(Ui.kvRow(this, "俯仰角", tvPitch));
        tvRoll = Ui.tv(this, "--", 15, Ui.TITLE);
        levelCard.addView(Ui.kvRow(this, "横滚角", tvRoll));
        root.addView(levelCard);

        LinearLayout note = Ui.card(this);
        note.addView(Ui.tv(this, "手机平放时指南针最准；靠近磁铁或金属会让指针偏。俯仰、横滚接近 0 表示放平了。",
                11, Ui.DIM));
        root.addView(note);

        setContentView(Ui.page(this, root));

        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Sensor rv = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        if (rv != null) {
            hasRotation = true;
            sensorManager.registerListener(this, rv, SensorManager.SENSOR_DELAY_UI);
        } else {
            hasRotation = false;
            Sensor acc = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            Sensor mag = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
            if (acc != null) {
                sensorManager.registerListener(this, acc, SensorManager.SENSOR_DELAY_UI);
            }
            if (mag != null) {
                sensorManager.registerListener(this, mag, SensorManager.SENSOR_DELAY_UI);
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        sensorManager.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rotMatrix, event.values);
            hasRotation = true;
        } else if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            lowPass(event.values, gravity);
            hasGravity = true;
        } else if (event.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) {
            lowPass(event.values, magnetic);
            hasMagnetic = true;
        }

        if (!hasRotation) {
            if (!hasGravity || !hasMagnetic) {
                return;
            }
            if (!SensorManager.getRotationMatrix(rotMatrix, null, gravity, magnetic)) {
                return;
            }
        }

        SensorManager.getOrientation(rotMatrix, orientation);
        float azimuth = (float) Math.toDegrees(orientation[0]);
        if (azimuth < 0) {
            azimuth += 360;
        }
        float pitch = (float) Math.toDegrees(orientation[1]);
        float roll = (float) Math.toDegrees(orientation[2]);

        compassView.setAzimuth(azimuth);
        tvDegree.setText(String.format(Locale.US, "%.0f°", azimuth));
        tvPitch.setText(String.format(Locale.US, "%.1f°", pitch));
        tvRoll.setText(String.format(Locale.US, "%.1f°", roll));
    }

    private void lowPass(float[] input, float[] output) {
        for (int i = 0; i < 3; i++) {
            output[i] = output[i] + 0.15f * (input[i] - output[i]);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    /** 画罗盘盘面和指针 */
    private static class CompassView extends View {

        private float azimuth = 0f;
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint needlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint hubPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        CompassView(Context context) {
            super(context);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(dp(2));
            ringPaint.setColor(0xFF2B3644);

            tickPaint.setStrokeWidth(dp(2));
            tickPaint.setColor(0xFF5B6675);

            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setColor(0xFFE5E7EB);
            textPaint.setTextSize(dp(16));
            textPaint.setFakeBoldText(true);

            needlePaint.setStrokeWidth(dp(4));
            needlePaint.setStrokeCap(Paint.Cap.ROUND);

            hubPaint.setColor(0xFF4ADE80);
        }

        void setAzimuth(float azimuth) {
            this.azimuth = azimuth;
            invalidate();
        }

        private float dp(float v) {
            return v * getResources().getDisplayMetrics().density;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float r = Math.min(cx, cy) - dp(22);
            if (r <= 0) {
                return;
            }

            canvas.drawCircle(cx, cy, r, ringPaint);

            canvas.save();
            canvas.rotate(-azimuth, cx, cy);

            for (int deg = 0; deg < 360; deg += 15) {
                canvas.save();
                canvas.rotate(deg, cx, cy);
                float len = (deg % 90 == 0) ? dp(16) : dp(8);
                canvas.drawLine(cx, cy - r, cx, cy - r + len, tickPaint);
                canvas.restore();
            }

            drawLetter(canvas, "N", cx, cy - r + dp(38), 0xFFF87171);
            drawLetter(canvas, "E", cx + r - dp(26), cy + dp(6), 0xFFE5E7EB);
            drawLetter(canvas, "S", cx, cy + r - dp(18), 0xFFE5E7EB);
            drawLetter(canvas, "W", cx - r + dp(26), cy + dp(6), 0xFFE5E7EB);

            // 指针
            needlePaint.setColor(0xFFF87171);
            canvas.drawLine(cx, cy, cx, cy - r * 0.72f, needlePaint);
            needlePaint.setColor(0xFF5B6675);
            canvas.drawLine(cx, cy, cx, cy + r * 0.72f, needlePaint);

            canvas.restore();

            canvas.drawCircle(cx, cy, dp(6), hubPaint);
        }

        private void drawLetter(Canvas canvas, String s, float x, float y, int color) {
            textPaint.setColor(color);
            canvas.drawText(s, x, y, textPaint);
        }
    }
}