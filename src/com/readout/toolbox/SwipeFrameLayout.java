package com.readout.toolbox;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.widget.FrameLayout;

/**
 * 只在"横向明显、纵向很浅"的手势上响应左右滑，用来切四个标签页。
 * 不拦截事件（始终交给 super 分发），所以页内滚动、点击、输入都不受影响。
 */
public class SwipeFrameLayout extends FrameLayout {

    public interface OnSwipeListener {
        void onSwipeLeft();

        void onSwipeRight();
    }

    private OnSwipeListener listener;
    private float downX;
    private float downY;
    private boolean dragging;

    public SwipeFrameLayout(Context context) {
        super(context);
    }

    public SwipeFrameLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public SwipeFrameLayout(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void setOnSwipeListener(OnSwipeListener l) {
        this.listener = l;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (listener != null) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = ev.getX();
                    downY = ev.getY();
                    dragging = false;
                    break;

                case MotionEvent.ACTION_MOVE:
                    if (!dragging) {
                        float dx = ev.getX() - downX;
                        float dy = ev.getY() - downY;
                        // 横向位移够大且明显大于纵向，才认为是在翻页
                        if (Math.abs(dx) > getWidth() * 0.08f
                                && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                            dragging = true;
                        }
                    }
                    break;

                case MotionEvent.ACTION_UP:
                    if (dragging) {
                        float dx = ev.getX() - downX;
                        float dy = ev.getY() - downY;
                        float minDx = Math.max(getWidth() * 0.16f, dp(72));
                        if (Math.abs(dx) > minDx
                                && Math.abs(dx) > Math.abs(dy) * 1.5f
                                && Math.abs(dy) < dp(90)) {
                            if (dx < 0) {
                                listener.onSwipeLeft();
                            } else {
                                listener.onSwipeRight();
                            }
                        }
                    }
                    dragging = false;
                    break;

                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    break;

                default:
                    break;
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
