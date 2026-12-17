package com.readout.toolbox;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/** 分享 / 复制：把纯文本交给系统分享面板，用户想发到哪就发到哪（微信、笔记、豆包等都行） */
public final class ShareUtil {

    private ShareUtil() {
    }

    public static void share(Activity activity, String subject, String text) {
        if (text == null || text.trim().isEmpty()) {
            Toast.makeText(activity, "没有可分享的内容", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_SUBJECT, subject);
        intent.putExtra(Intent.EXTRA_TEXT, text);
        try {
            activity.startActivity(Intent.createChooser(intent, subject));
        } catch (Exception e) {
            Toast.makeText(activity, "没有可用的分享应用", Toast.LENGTH_SHORT).show();
        }
    }

    public static void copy(Context context, String label, String text) {
        ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) {
            return;
        }
        cm.setPrimaryClip(ClipData.newPlainText(label, text));
        Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show();
    }
}
