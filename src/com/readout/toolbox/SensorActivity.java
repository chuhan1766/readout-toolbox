package com.readout.toolbox;

import android.app.Activity;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/** 传感器面板：光照、气压与海拔、加速度、陀螺仪、磁场、距离 */
public class SensorActivity extends Activity implements SensorEventListener {

    private SensorManager sensorManager;
    private TextView tvLight, tvPressure, tvAltitude, tvAccel, tvGyro, tvMag, tvProximity, tvSteps;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = Ui.column(this);
        root.addView(Ui.header(this, "传感器"));

        LinearLayout card = Ui.card(this);
        tvLight = Ui.tv(this, "--", 15, Ui.TITLE);
        card.addView(Ui.kvRow(this, "光照", tvLight));
        tvPressure = Ui.tv(this, "--", 15, Ui.TITLE);
        card.addView(Ui.kvRow(this, "气压", tvPressure));
        tvAltitude = Ui.tv(this, "--", 15, Ui.TITLE);
        card.addView(Ui.kvRow(this, "估算海拔", tvAltitude));
        tvProximity = Ui.tv(this, "--", 15, Ui.TITLE);
        card.addView(Ui.kvRow(this, "距离感应", tvProximity));
        root.addView(card);

        LinearLayout card2 = Ui.card(this);
        tvAccel = Ui.mono(this, "--", 14, Ui.ACCENT, false);
        card2.addView(Ui.kvRow(this, "加速度", tvAccel));
        tvGyro = Ui.mono(this, "--", 14, Ui.ACCENT, false);
        card2.addView(Ui.kvRow(this, "陀螺仪", tvGyro));
        tvMag = Ui.mono(this, "--", 14, Ui.ACCENT, false);
        card2.addView(Ui.kvRow(this, "磁场", tvMag));
        root.addView(card2);

        LinearLayout note = Ui.card(this);
        tvSteps = Ui.tv(this, "数值每秒刷新多次，单位依次为 m/s²、rad/s、μT", 11, Ui.DIM);
        note.addView(tvSteps);
        root.addView(note);

        setContentView(Ui.page(this, root));

        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        register(Sensor.TYPE_LIGHT);
        register(Sensor.TYPE_PRESSURE);
        register(Sensor.TYPE_ACCELEROMETER);
        register(Sensor.TYPE_GYROSCOPE);
        register(Sensor.TYPE_MAGNETIC_FIELD);
        register(Sensor.TYPE_PROXIMITY);
    }

    @Override
    protected void onPause() {
        super.onPause();
        sensorManager.unregisterListener(this);
    }

    private void register(int type) {
        Sensor s = sensorManager.getDefaultSensor(type);
        if (s != null) {
            sensorManager.registerListener(this, s, SensorManager.SENSOR_DELAY_UI);
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        switch (event.sensor.getType()) {
            case Sensor.TYPE_LIGHT:
                tvLight.setText(String.format(Locale.US, "%.0f lx", event.values[0]));
                break;
            case Sensor.TYPE_PRESSURE:
                float hpa = event.values[0];
                tvPressure.setText(String.format(Locale.US, "%.2f hPa", hpa));
                double altitude = 44330.0 * (1.0 - Math.pow(hpa / 1013.25, 0.1903));
                tvAltitude.setText(String.format(Locale.US, "%.0f m", altitude));
                break;
            case Sensor.TYPE_ACCELEROMETER:
                tvAccel.setText(String.format(Locale.US, "%.2f, %.2f, %.2f",
                        event.values[0], event.values[1], event.values[2]));
                break;
            case Sensor.TYPE_GYROSCOPE:
                tvGyro.setText(String.format(Locale.US, "%.3f, %.3f, %.3f",
                        event.values[0], event.values[1], event.values[2]));
                break;
            case Sensor.TYPE_MAGNETIC_FIELD:
                tvMag.setText(String.format(Locale.US, "%.1f, %.1f, %.1f",
                        event.values[0], event.values[1], event.values[2]));
                break;
            case Sensor.TYPE_PROXIMITY:
                tvProximity.setText(String.format(Locale.US, "%.0f cm", event.values[0]));
                break;
            default:
                break;
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }
}