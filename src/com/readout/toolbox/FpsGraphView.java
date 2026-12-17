package com.readout.toolbox;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/** 帧率历史折线图（自绘，无第三方依赖） */
public class FpsGraphView extends View {

    private final int[] data = new int[FpsMeter.HISTORY_SIZE];
    private int count = 0;

    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path linePath = new Path();
    private final Path fillPath = new Path();

    public FpsGraphView(Context context) {
        super(context);
        init();
    }

    public FpsGraphView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(dp(2f));
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setColor(0xFF60A5FA);

        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(dp(1f));
        gridPaint.setColor(0x1FFFFFFF);

        labelPaint.setColor(0xFF5B6675);
        labelPaint.setTextSize(dp(9f));

        fillPaint.setStyle(Paint.Style.FILL);
    }

    public void setData(int[] src, int n) {
        count = Math.min(n, data.length);
        System.arraycopy(src, 0, data, 0, count);
        invalidate();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int w = getWidth();
        int h = getHeight();
        float padLeft = dp(24f);
        float padBottom = dp(12f);
        float padTop = dp(4f);
        float plotW = w - padLeft;
        float plotH = h - padBottom - padTop;
        if (plotW <= 1 || plotH <= 1) {
            return;
        }

        // 纵轴上限：至少 120，超过则向上取整到 30 的倍数
        int maxValue = 120;
        for (int i = 0; i < count; i++) {
            if (data[i] > maxValue) {
                maxValue = (data[i] / 30 + 1) * 30;
            }
        }

        // 参考线 + 刻度
        int[] guides = {0, 30, 60, 90, 120};
        for (int g : guides) {
            if (g > maxValue) {
                continue;
            }
            float y = padTop + plotH * (1f - g / (float) maxValue);
            canvas.drawLine(padLeft, y, w, y, gridPaint);
            canvas.drawText(String.valueOf(g), dp(2f), y + dp(3f), labelPaint);
        }

        if (count < 2) {
            return;
        }

        linePath.reset();
        fillPath.reset();

        float stepX = plotW / (FpsMeter.HISTORY_SIZE - 1);
        float startX = padLeft + plotW - (count - 1) * stepX;

        for (int i = 0; i < count; i++) {
            float x = startX + i * stepX;
            float value = Math.min(data[i], maxValue);
            float y = padTop + plotH * (1f - value / (float) maxValue);
            if (i == 0) {
                linePath.moveTo(x, y);
                fillPath.moveTo(x, padTop + plotH);
                fillPath.lineTo(x, y);
            } else {
                linePath.lineTo(x, y);
                fillPath.lineTo(x, y);
            }
        }
        fillPath.lineTo(startX + (count - 1) * stepX, padTop + plotH);
        fillPath.close();

        fillPaint.setShader(new LinearGradient(0, padTop, 0, padTop + plotH,
                Color.argb(90, 96, 165, 250), Color.argb(0, 96, 165, 250), Shader.TileMode.CLAMP));
        canvas.drawPath(fillPath, fillPaint);
        canvas.drawPath(linePath, linePaint);
    }
}