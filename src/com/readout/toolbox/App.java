package com.readout.toolbox;

import android.app.Application;

/** 全局入口：装上崩溃捕获，出问题能直接看到堆栈 */
public class App extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        Thread.setDefaultUncaughtExceptionHandler(new CrashCatcher(this));
    }
}