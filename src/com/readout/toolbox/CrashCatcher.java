package com.readout.toolbox;

import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 捕获未处理异常：存文件 + 直接把堆栈甩到屏幕上 */
public class CrashCatcher implements Thread.UncaughtExceptionHandler {

    static final String CRASH_FILE = "last_crash.txt";

    private final Context app;

    CrashCatcher(Context app) {
        this.app = app;
    }

    @Override
    public void uncaughtException(Thread thread, Throwable e) {
        String text = build(e);
        save(text);
        try {
            Intent i = new Intent(app, CrashActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            i.putExtra(CrashActivity.EXTRA_TRACE, text);
            app.startActivity(i);
            Thread.sleep(800);
        } catch (Throwable ignored) {
        }
        android.os.Process.killProcess(android.os.Process.myPid());
        System.exit(10);
    }

    private String build(Throwable e) {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        e.printStackTrace(pw);
        pw.flush();
        String head = "时间 " + new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date())
                + "\n机型 " + Build.MANUFACTURER + " " + Build.MODEL
                + "\n系统 Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"
                + "\n版本 " + versionName()
                + "\n\n";
        return head + sw.toString();
    }

    private String versionName() {
        try {
            return app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    private void save(String text) {
        try {
            File f = new File(app.getFilesDir(), CRASH_FILE);
            FileOutputStream out = new FileOutputStream(f);
            out.write(text.getBytes("UTF-8"));
            out.close();
        } catch (Throwable ignored) {
        }
    }

    static String readLast(Context ctx) {
        try {
            File f = new File(ctx.getFilesDir(), CRASH_FILE);
            if (!f.exists()) return "";
            byte[] buf = new byte[(int) f.length()];
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            int n = in.read(buf);
            in.close();
            return n <= 0 ? "" : new String(buf, 0, n, "UTF-8");
        } catch (Throwable e) {
            return "";
        }
    }
}