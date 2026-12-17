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

/** 电流趋势折线图：纵轴自动取整，刻度按 A 显示 */
public class CurrentGraphView extends View {

    private final int[] data = new int[CurrentMeter.HISTORY_SIZE];
    private int count = 0;

    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path linePath = new Path();
    private final Path fillPath = new Path();

    public CurrentGraphView(Context context) {
        super(context);
        init();
    }

    public CurrentGraphView(Context context, AttributeSet attrs) {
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

    /** 把最大值取整到好看的刻度 */
    private int niceCeil(int value) {
        if (value <= 200) {
            return 200;
        }
        int step = (int) Math.pow(10, Math.floor(Math.log10(value)));
        int[] mults = {1, 2, 5, 10};
        for (int m : mults) {
            int candidate = step * m;
            if (value <= candidate) {
                return candidate;
            }
        }
        return step * 10;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int w = getWidth();
        int h = getHeight();
        float padLeft = dp(30f);
        float padBottom = dp(12f);
        float padTop = dp(4f);
        float plotW = w - padLeft;
        float plotH = h - padBottom - padTop;
        if (plotW <= 1 || plotH <= 1) {
            return;
        }

        int maxSample = 0;
        for (int i = 0; i < count; i++) {
            maxSample = Math.max(maxSample, data[i]);
        }
        int maxValue = niceCeil(Math.max(maxSample, 200));

        // 0 / 50% / 100% 三条参考线
        for (int i = 0; i <= 2; i++) {
            float ratio = i / 2f;
            float y = padTop + plotH * (1f - ratio);
            canvas.drawLine(padLeft, y, w, y, gridPaint);
            int value = Math.round(maxValue * ratio);
            String label = value >= 1000
                    ? String.format(java.util.Locale.US, "%.1fA", value / 1000f)
                    : String.valueOf(value);
            canvas.drawText(label, dp(2f), y + dp(3f), labelPaint);
        }

        if (count < 2) {
            return;
        }

        linePath.reset();
        fillPath.reset();

        float stepX = plotW / (CurrentMeter.HISTORY_SIZE - 1);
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
                Color.argb(80, 96, 165, 250), Color.argb(0, 96, 165, 250), Shader.TileMode.CLAMP));
        canvas.drawPath(fillPath, fillPaint);
        canvas.drawPath(linePath, linePaint);
    }
}