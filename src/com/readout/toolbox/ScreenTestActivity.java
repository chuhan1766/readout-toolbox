package com.readout.toolbox;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

/** 屏幕测试：纯色全屏轮播，点一下换色，走完自动退出 */
public class ScreenTestActivity extends Activity {

    private static final int[] COLORS = {
            0xFFFFFFFF, 0xFF000000, 0xFFFF0000, 0xFF00FF00,
            0xFF0000FF, 0xFF808080, 0xFF101010
    };
    private static final String[] NAMES = {
            "白色", "黑色", "红色", "绿色", "蓝色", "灰色", "深灰"
    };

    private int index = 0;
    private View view;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        view = new View(this);
        view.setBackgroundColor(COLORS[0]);
        view.setOnClickListener(v -> next());
        setContentView(view);

        goFullscreen();
        Toast.makeText(this, "白色 · 点击屏幕换色，返回键退出", Toast.LENGTH_SHORT).show();
    }

    private void next() {
        index++;
        if (index >= COLORS.length) {
            index = 0;
            Toast.makeText(this, "测试结束", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        view.setBackgroundColor(COLORS[index]);
        Toast.makeText(this, NAMES[index], Toast.LENGTH_SHORT).show();
    }

    @SuppressWarnings("deprecation")
    private void goFullscreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            android.view.WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.hide(android.view.WindowInsets.Type.systemBars());
                controller.setSystemBarsBehavior(
                        android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            view.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }
}