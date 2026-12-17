package com.readout.toolbox;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import java.util.List;
import java.util.Locale;

/**
 * 充电曲线：主看功率（蓝），温度做副线（黄），横轴是分钟。
 * 自己画，不引第三方库。
 */
public class ChargeCurveView extends View {

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tempLine = new Paint(Paint.ANTI_ALIAS_FLAG);

    private List<ChargeLog.Sample> data;

    public ChargeCurveView(Context context) {
        super(context);
        init();
    }

    public ChargeCurveView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(dp(2f));
        line.setColor(Ui.ACCENT);

        tempLine.setStyle(Paint.Style.STROKE);
        tempLine.setStrokeWidth(dp(1.4f));
        tempLine.setColor(Ui.AMBER);

        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0x3360A5FA);

        grid.setStyle(Paint.Style.STROKE);
        grid.setStrokeWidth(dp(1f));
        grid.setColor(0xFF232B36);

        text.setColor(Ui.DIM);
        text.setTextSize(dp(9.5f));
    }

    public void setData(List<ChargeLog.Sample> samples) {
        this.data = samples;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        float padLeft = dp(30);
        float padRight = dp(8);
        float padTop = dp(8);
        float padBottom = dp(16);
        float plotW = w - padLeft - padRight;
        float plotH = h - padTop - padBottom;

        // 网格：3 条横线
        for (int i = 0; i <= 3; i++) {
            float y = padTop + plotH * i / 3f;
            canvas.drawLine(padLeft, y, w - padRight, y, grid);
        }
        canvas.drawLine(padLeft, padTop, padLeft, padTop + plotH, grid);

        if (data == null || data.size() < 2) {
            canvas.drawText("插上充电器并停留一会儿，这里会出现曲线", padLeft + dp(4), padTop + plotH / 2, text);
            return;
        }

        long t0 = data.get(0).t;
        long spanMs = Math.max(60000L, data.get(data.size() - 1).t - t0);
        float maxW = 5f;
        for (ChargeLog.Sample s : data) {
            maxW = Math.max(maxW, s.powerW());
        }
        maxW = (float) (Math.ceil(maxW / 5f) * 5f + 5f);

        // 功率刻度
        canvas.drawText(String.format(Locale.US, "%.0fW", maxW), dp(2), padTop + dp(8), text);
        canvas.drawText("0", dp(2), padTop + plotH, text);
        canvas.drawText("0", padLeft, h - dp(3), text);
        canvas.drawText((spanMs / 60000) + " 分钟", w - padRight - dp(46), h - dp(3), text);

        Path path = new Path();
        Path area = new Path();
        for (int i = 0; i < data.size(); i++) {
            ChargeLog.Sample s = data.get(i);
            float x = padLeft + plotW * (s.t - t0) / spanMs;
            float y = padTop + plotH * (1f - Math.min(1f, s.powerW() / maxW));
            if (i == 0) {
                path.moveTo(x, y);
                area.moveTo(x, padTop + plotH);
                area.lineTo(x, y);
            } else {
                path.lineTo(x, y);
                area.lineTo(x, y);
            }
        }
        area.lineTo(padLeft + plotW, padTop + plotH);
        area.close();
        canvas.drawPath(area, fill);
        canvas.drawPath(path, line);

        // 温度副线：25–50℃ 映射到画布高度
        Path tp = new Path();
        boolean started = false;
        for (ChargeLog.Sample s : data) {
            if (s.tempC() <= 1f) {
                continue;
            }
            float x = padLeft + plotW * (s.t - t0) / spanMs;
            float ratio = (s.tempC() - 25f) / 25f;
            float y = padTop + plotH * (1f - Math.max(0f, Math.min(1f, ratio)));
            if (!started) {
                tp.moveTo(x, y);
                started = true;
            } else {
                tp.lineTo(x, y);
            }
        }
        if (started) {
            canvas.drawPath(tp, tempLine);
        }
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
