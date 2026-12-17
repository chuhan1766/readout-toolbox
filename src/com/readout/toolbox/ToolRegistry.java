package com.readout.toolbox;

import android.app.Activity;

import java.util.ArrayList;
import java.util.List;

/**
 * 工具清单：名称、副标题、搜索关键词、目标页面。
 * 工具页由这份清单动态生成，加工具只改这里，不用动布局。
 */
public final class ToolRegistry {

    public static final class Tool {
        public final String key;
        public final String title;
        public final String desc;
        public final String keywords;
        public final Class<? extends Activity> target;

        Tool(String key, String title, String desc, String keywords, Class<? extends Activity> target) {
            this.key = key;
            this.title = title;
            this.desc = desc;
            this.keywords = keywords;
            this.target = target;
        }
    }

    private ToolRegistry() {
    }

    public static List<Tool> all() {
        List<Tool> list = new ArrayList<>();
        list.add(new Tool("net", "实时网速", "上下行速度与延迟",
                "网速 速度 流量 上下行 带宽", NetSpeedActivity.class));
        list.add(new Tool("wifi", "网络诊断", "信号强度与丢包",
                "网络 wifi 无线 延迟 丢包 信号 诊断", WifiActivity.class));
        list.add(new Tool("charge", "充电监测", "功率 · 温度 · 限流判断",
                "充电 快充 功率 瓦 温度 曲线 csv 记录 变慢 限流", ChargeMonitorActivity.class));
        list.add(new Tool("text", "文字工具箱", "编码 · 哈希 · 字数统计",
                "文字 base64 url 编码 解码 md5 sha 哈希 字数 json 大小写", TextToolsActivity.class));
        list.add(new Tool("settings", "设置快捷入口", "权限 · 通知 · 电池优化",
                "设置 权限 通知 悬浮窗 电池优化 开发者 usb 使用情况", SettingsShortcutsActivity.class));
        list.add(new Tool("usage", "使用时长", "各应用今日用时",
                "使用时长 用时 app 统计 屏幕时间", UsageStatsActivity.class));
        list.add(new Tool("noise", "噪音计", "实时分贝与峰值",
                "噪音 分贝 db 声音 麦克风", NoiseActivity.class));
        list.add(new Tool("sensor", "传感器", "光照 · 气压 · 姿态",
                "传感器 光照 气压 姿态 陀螺仪 加速度", SensorActivity.class));
        list.add(new Tool("device", "设备信息", "型号 · 屏幕 · 内存",
                "设备 信息 型号 屏幕 分辨率 内存 cpu", DeviceInfoActivity.class));
        list.add(new Tool("compass", "指南针", "方位角与水平仪",
                "指南针 方向 方位角 水平仪 倾斜", CompassActivity.class));
        list.add(new Tool("screen", "屏幕测试", "纯色查坏点漏光",
                "屏幕 测试 坏点 漏光 纯色", ScreenTestActivity.class));
        list.add(new Tool("torch", "手电筒", "一键开关闪光灯",
                "手电筒 闪光灯 照明", FlashlightActivity.class));
        list.add(new Tool("pomodoro", "番茄钟", "专注计时，结束提醒",
                "番茄钟 计时 专注 倒计时 提醒", PomodoroActivity.class));
        return list;
    }
}
