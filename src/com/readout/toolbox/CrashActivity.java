package com.readout.toolbox;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** 闪退时把堆栈显示出来，方便截图反馈 */
public class CrashActivity extends Activity {

    static final String EXTRA_TRACE = "trace";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String trace = getIntent().getStringExtra(EXTRA_TRACE);
        if (TextUtils.isEmpty(trace)) trace = CrashCatcher.readLast(this);
        if (TextUtils.isEmpty(trace)) trace = "没有记录到错误信息。";

        int pad = (int) (16 * getResources().getDisplayMetrics().density);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF14161A);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("读数工具箱 出错了");
        title.setTextColor(0xFFFF6B6B);
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0, pad, 0, pad / 2);
        root.addView(title);

        TextView hint = new TextView(this);
        hint.setText("先看下面的判读，再决定要不要把堆栈发出去。");
        hint.setTextColor(0xFF8A94A6);
        hint.setTextSize(13);
        hint.setPadding(0, 0, 0, pad / 2);
        root.addView(hint);

        // 本地判读：把异常翻译成人话
        CrashAdvisor.Advice advice = CrashAdvisor.analyze(trace);
        TextView adv = new TextView(this);
        adv.setText(advice.toText());
        adv.setTextColor(0xFFBFD7FE);
        adv.setTextSize(13);
        adv.setLineSpacing(pad / 4f, 1f);
        adv.setTextIsSelectable(true);
        adv.setPadding(pad, pad, pad, pad);
        GradientDrawable card = new GradientDrawable();
        card.setColor(0xFF1B2430);
        card.setCornerRadius(pad);
        adv.setBackground(card);
        root.addView(adv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView body = new TextView(this);
        body.setText(trace);
        body.setTextColor(0xFFE6E8EB);
        body.setTextSize(10);
        body.setTypeface(Typeface.MONOSPACE);
        body.setTextIsSelectable(true);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(body, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(scroll, sp);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, pad, 0, 0);

        Button copy = new Button(this);
        copy.setText("复制");
        copy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("crash", body.getText()));
                Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show();
            }
        });
        bar.addView(copy, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button share = new Button(this);
        share.setText("分享");
        share.setOnClickListener(v -> ShareUtil.share(this, "读数工具箱崩溃信息",
                advice.toText() + "\n\n" + body.getText()));
        bar.addView(share, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button close = new Button(this);
        close.setText("关闭");
        close.setOnClickListener(v -> finish());
        bar.addView(close, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        root.addView(bar);

        setContentView(root);
    }
}