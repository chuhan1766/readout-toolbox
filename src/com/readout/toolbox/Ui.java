package com.readout.toolbox;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 代码里搭界面用的小工具，省得每个页面都写一堆重复属性 */
public final class Ui {

    public static final int BG = 0xFF0E1116;
    public static final int CARD = 0xFF171C24;
    public static final int STROKE = 0xFF232B36;
    public static final int TITLE = 0xFFE5E7EB;
    public static final int LABEL = 0xFF7C8899;
    public static final int DIM = 0xFF5B6675;
    public static final int ACCENT = 0xFF60A5FA;
    public static final int GREEN = 0xFF4ADE80;
    public static final int AMBER = 0xFFFBBF24;
    /** 正文颜色，比标题稍暗 */
    public static final int TEXT = 0xFFC9D1DB;
    /** 卡片里的次级底（按钮、小格子） */
    public static final int CARD_ALT = 0xFF1E242D;

    private Ui() {
    }

    public static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    public static TextView tv(Context c, CharSequence s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        return t;
    }

    public static TextView mono(Context c, CharSequence s, float sp, int color, boolean bold) {
        TextView t = tv(c, s, sp, color);
        t.setTypeface(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL);
        return t;
    }

    public static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout rowLine(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static GradientDrawable rounded(Context c, int color, float radiusDp, int strokeColor) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(c, radiusDp));
        if (strokeColor != 0) {
            bg.setStroke(Math.max(1, dp(c, 1)), strokeColor);
        }
        return bg;
    }

    /** 一张卡片（带圆角、边框、内边距、上间距） */
    public static LinearLayout card(Context c) {
        LinearLayout l = column(c);
        l.setBackground(rounded(c, CARD, 18, STROKE));
        int p = dp(c, 18);
        l.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 12);
        l.setLayoutParams(lp);
        return l;
    }

    /** 左标题右数值的一行 */
    public static LinearLayout kvRow(Context c, String label, TextView value) {
        LinearLayout row = rowLine(c);
        TextView l = tv(c, label, 14, LABEL);
        l.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(l);
        row.addView(value);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(c, 12);
        row.setLayoutParams(rlp);
        return row;
    }

    public static TextView header(Context c, String text) {
        TextView t = tv(c, text, 22, TITLE);
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 8);
        lp.bottomMargin = dp(c, 2);
        t.setLayoutParams(lp);
        return t;
    }

    /** 整页容器：深色 + 可滚动 */
    public static ScrollView page(Context c, LinearLayout content) {
        content.setPadding(dp(c, 20), dp(c, 18), dp(c, 20), dp(c, 24));
        content.setBackgroundColor(BG);
        ScrollView sv = new ScrollView(c);
        sv.setFillViewport(true);
        sv.setBackgroundColor(BG);
        sv.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return sv;
    }

    public static void topMargin(Context c, View v, float dpValue) {
        ViewGroup.LayoutParams p = v.getLayoutParams();
        if (!(p instanceof LinearLayout.LayoutParams)) {
            p = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        ((LinearLayout.LayoutParams) p).topMargin = dp(c, dpValue);
        v.setLayoutParams(p);
    }
}