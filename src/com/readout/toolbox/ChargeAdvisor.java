package com.readout.toolbox;

import java.util.Locale;

/** 充电速度的本地判读：只看系统读数，不参与充电协议，也不改任何系统设置 */
public final class ChargeAdvisor {

    public static final int OK = 0;
    public static final int WARN = 1;
    public static final int BAD = 2;

    public static final class Tip {
        public final String title;
        public final String body;
        public final int severity;

        Tip(String title, String body, int severity) {
            this.title = title;
            this.body = body;
            this.severity = severity;
        }

        public int color() {
            return severity == BAD ? 0xFFF87171 : severity == WARN ? Ui.AMBER : Ui.GREEN;
        }
    }

    private ChargeAdvisor() {
    }

    /**
     * @param charging  系统是否报告正在充电
     * @param plugged   是否插着线（0 表示没插）
     * @param powerW    当前功率
     * @param peakW     本次充电见过的最高功率
     * @param tempC     电池温度
     * @param level     电量百分比
     * @param screenOn  屏幕是否亮着
     */
    public static Tip judge(boolean charging, int plugged, float powerW, float peakW,
                            float tempC, int level, boolean screenOn) {
        if (!charging) {
            if (plugged != 0) {
                return new Tip("插着线，但系统没在充电",
                        "常见原因：接口有灰或没插到底、线材不支持当前协议、电池温度过高被系统暂停、或者已经到了"
                                + "充电上限（80% / 100% 保护）。先擦一下接口，换根线试试。", WARN);
            }
            return new Tip("现在没在充电",
                    "插上充电器后，这里会每秒刷新功率和温度，并记录整段曲线。", OK);
        }

        if (tempC >= 43f) {
            return new Tip(String.format(Locale.US, "电池 %.0f℃，系统正在强行限功率", tempC),
                    "温度是现在最大的瓶颈，不是充电头。摘掉手机壳、别压在被子枕头下、移到阴凉处，"
                            + "温度回落到 38℃ 以下通常会自动恢复满速。边充边玩时会一直卡在这个状态。", BAD);
        }

        if (level >= 90) {
            return new Tip("已进入涓流阶段，慢是正常的",
                    "90% 以后手机会主动把电流压小以保护电池，这段本来就不该快。"
                            + "想缩短总时间，前面 20%–80% 那段才是关键。", OK);
        }

        if (peakW >= 12f && powerW < peakW * 0.6f) {
            if (tempC >= 38f) {
                return new Tip(String.format(Locale.US, "功率从 %.0fW 掉到 %.0fW，是温度在限流", peakW, powerW),
                        "这是最常见的「看着在快充、其实没在快」。先降温：摘壳、别压着、别边充边玩，"
                                + "温度下来功率会自己回升。", WARN);
            }
            return new Tip(String.format(Locale.US, "功率从 %.0fW 掉到 %.0fW，温度并不高", peakW, powerW),
                    "温度正常却掉功率，通常指向三件事：线材太细或接触不良、充电头与手机协议不匹配、"
                            + "或者充电头本身过热降额。先换一根原装或规格更高的线试试。", WARN);
        }

        if (powerW < 3f) {
            return new Tip(String.format(Locale.US, "功率只有 %.1fW，明显偏低", powerW),
                    "这个数值接近「只维持待机」。检查：接口是否有灰、线是否老化、充电头是否插在排插或延长线上、"
                            + "是否用了不支持快充的电脑 USB 口。", WARN);
        }

        if (screenOn && powerW < 8f) {
            return new Tip("屏幕亮着在分流，充电自然慢",
                    "亮屏、高亮度、后台跑应用时，充电头进来的电有大半供给了屏幕和处理器，进电池的就少了。"
                            + "想快就按灭屏幕放一会儿。", WARN);
        }

        return new Tip("当前状态正常，正在按可用功率充电",
                "功率接近本次峰值，温度也在合理区间。想让总时间更短，唯一有效的做法还是别边充边玩、"
                        + "别让它发热。", OK);
    }
}
