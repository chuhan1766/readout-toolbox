package com.readout.toolbox;

import android.content.Context;
import android.os.BatteryManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 电池体检报告：本地规则判读，不联网、不调模型。
 *
 * 输入全是公开 API 能拿到的即时值（电量、电流、电压、温度、充电时长、容量估算），
 * 输出是给人看的中文结论。拿不到的量一律不提，不猜。
 */
public final class BatteryReport {

    /** 一次采样快照，由调用方填好后交给 {@link #build} */
    public static final class Snapshot {
        public int level = -1;
        public boolean charging;
        public int plugged;
        public float currentMa = Float.NaN;
        public int voltageMv = -1;
        public float tempC = Float.NaN;
        public long chargingMs = -1;
        public long usageMs = -1;
        public int[] hist = new int[0];
        public int histCount;
        public int capacityMah;
        public String model = "";
        public String android = "";
    }

    private BatteryReport() {
    }

    /**
     * 估算电池设计容量（mAh）。优先用库仑计反推，退回 PowerProfile 反射，都失败返回 0。
     * 0 表示未知，报告里会跳过所有依赖容量的估算。
     */
    public static int estimateCapacityMah(Context ctx, BatteryManager bm, int level) {
        if (level <= 0) {
            return 0;
        }
        try {
            int chargeUah = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
            if (chargeUah > 0) {
                int cap = Math.round(chargeUah / 1000f * 100f / level);
                if (cap >= 1500 && cap <= 12000) {
                    return cap;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            Class<?> cls = Class.forName("android.os.PowerProfile");
            Object profile = cls.getConstructor(Context.class).newInstance(ctx);
            Object value = cls.getMethod("getBatteryCapacity").invoke(profile);
            if (value instanceof Double) {
                double cap = (Double) value;
                if (cap >= 1500 && cap <= 12000) {
                    return (int) Math.round(cap);
                }
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    /** 生成报告正文（纯文本，可直接分享） */
    public static String build(Snapshot s) {
        StringBuilder sb = new StringBuilder();
        String time = new SimpleDateFormat("MM-dd HH:mm", Locale.US).format(new Date());

        sb.append("电池体检 · ").append(time).append('\n');
        sb.append(s.model.isEmpty() ? "本机" : s.model);
        if (!s.android.isEmpty()) {
            sb.append(" · Android ").append(s.android);
        }
        if (s.level >= 0) {
            sb.append(" · ").append(s.level).append('%');
        }
        sb.append("\n\n");

        boolean hasCurrent = !Float.isNaN(s.currentMa);
        float watt = Float.NaN;
        if (hasCurrent && s.voltageMv > 0) {
            watt = Math.abs(s.currentMa) / 1000f * (s.voltageMv / 1000f);
        }
        boolean hasTemp = !Float.isNaN(s.tempC);

        // ---------- 现在 ----------
        sb.append("【现在】\n");
        sb.append(s.charging ? "充电中" : "未充电").append(plugText(s.plugged));
        if (s.charging && s.chargingMs > 0) {
            sb.append(" · 已充 ").append(duration(s.chargingMs));
        } else if (!s.charging && s.usageMs > 0) {
            sb.append(" · 已用 ").append(duration(s.usageMs));
        }
        sb.append('\n');

        if (hasCurrent) {
            sb.append("电流 ").append(Fmt.currentAbs(s.currentMa));
            if (s.charging) {
                sb.append(s.currentMa < 0 ? " 流入" : " 流出");
            }
            if (s.voltageMv > 0) {
                sb.append(" · 电压 ").append(f2(s.voltageMv / 1000f)).append(" V");
            }
            if (!Float.isNaN(watt)) {
                sb.append(" · 功率 ").append(f1(watt)).append(" W");
            }
            sb.append('\n');
            if (s.histCount > 1) {
                float sum = 0;
                for (int i = 0; i < s.histCount && i < s.hist.length; i++) {
                    sum += s.hist[i];
                }
                sb.append("近 ").append(s.histCount).append(" 秒均值 ")
                        .append(Fmt.currentAbs(sum / s.histCount)).append('\n');
            }
        } else {
            sb.append("电流 --（这台设备的系统没开放电流读数）\n");
        }
        if (hasTemp) {
            sb.append("温度 ").append(f1(s.tempC)).append(" ℃\n");
        }
        sb.append('\n');

        // ---------- 判读 ----------
        List<String> reads = new ArrayList<>();
        if (!Float.isNaN(watt) && s.charging && s.level >= 99 && watt < 3) {
            reads.add("已充满，功率只剩 " + f1(watt) + " W 涓流，正常，可以拔了");
        } else if (!Float.isNaN(watt) && s.charging) {
            if (watt < 3) {
                reads.add("充电功率 " + f1(watt) + " W：接近涓流，多半已充到 80% 以上，或充电头功率偏小");
            } else if (watt < 10) {
                reads.add("充电功率 " + f1(watt) + " W：常规充电速度，正常");
            } else if (watt < 25) {
                reads.add("充电功率 " + f1(watt) + " W：快充档，正常");
            } else {
                reads.add("充电功率 " + f1(watt) + " W：高功率快充，机身发热会更明显");
            }
        } else if (!Float.isNaN(watt) && Math.abs(s.currentMa) < 20) {
            reads.add("电流读数为 0：这台设备此刻可能没在报数，本条不作判读");
        } else if (!Float.isNaN(watt)) {
            if (watt < 1.5f) {
                reads.add("整机耗电 " + f1(watt) + " W：待机级，很省");
            } else if (watt < 4) {
                reads.add("整机耗电 " + f1(watt) + " W：轻度使用");
            } else if (watt < 8) {
                reads.add("整机耗电 " + f1(watt) + " W：中度使用，典型刷视频/聊天水平");
            } else {
                reads.add("整机耗电 " + f1(watt) + " W：高负载，游戏或大应用正在跑");
            }
        }
        if (hasTemp) {
            reads.add(tempRead(s.tempC, s.charging));
        }
        if (!s.charging && hasCurrent && Float.isNaN(watt)) {
            float amp = Math.abs(s.currentMa);
            if (amp < 300) {
                reads.add("放电电流 " + Fmt.currentAbs(amp) + "：接近待机，正常");
            } else if (amp < 900) {
                reads.add("放电电流 " + Fmt.currentAbs(amp) + "：轻度使用水平");
            } else {
                reads.add("放电电流 " + Fmt.currentAbs(amp) + "：偏高，屏幕或大应用在吃电");
            }
        }
        if (s.charging && hasCurrent && s.capacityMah > 0) {
            float rate = Math.abs(s.currentMa) / s.capacityMah;
            if (rate < 0.25f) {
                reads.add("电流约 " + f2(rate) + "C：很温和，对电池友好");
            } else if (rate < 0.55f) {
                reads.add("电流约 " + f2(rate) + "C：正常水平");
            } else if (rate < 1.0f) {
                reads.add("电流约 " + f2(rate) + "C：偏快，换来速度、牺牲一点寿命");
            } else {
                reads.add("电流约 " + f2(rate) + "C：很快，长期这样充电池老化会明显加快");
            }
        }
        if (s.charging && hasCurrent && s.capacityMah > 0
                && s.level >= 0 && s.level < 100 && Math.abs(s.currentMa) > 200) {
            float remainMah = s.capacityMah * (100 - s.level) / 100f;
            int minutes = Math.round(remainMah / Math.abs(s.currentMa) * 60);
            reads.add("按当前电流估算，充满还要约 " + minutes(minutes) + "（越接近满电越慢，实际会更久）");
        }
        if (!s.charging && hasCurrent && s.capacityMah > 0 && s.level > 0
                && Math.abs(s.currentMa) > 100) {
            float remainMah = s.capacityMah * s.level / 100f;
            int minutes = Math.round(remainMah / Math.abs(s.currentMa) * 60);
            reads.add("按当前耗电估算，还能用约 " + minutes(minutes) + "（亮屏待机差别很大，只看趋势）");
        }
        if (reads.isEmpty()) {
            reads.add("这台设备开放的读数太少，只能给有限判断");
        }
        sb.append("【判读】\n");
        for (String line : reads) {
            sb.append("· ").append(line).append('\n');
        }
        sb.append('\n');

        // ---------- 建议 ----------
        sb.append("【建议】\n");
        for (String line : advises(s, watt, hasTemp)) {
            sb.append("· ").append(line).append('\n');
        }
        sb.append('\n');

        sb.append("数据来自系统公开接口，全部在本机计算，不上传。");
        sb.append(s.capacityMah > 0
                ? "容量按 " + s.capacityMah + " mAh 估算。"
                : "容量未知，涉及容量的估算已省略。");
        return sb.toString();
    }

    /** 分享用的开场白：让对面（人或 AI）知道这是什么、要它干什么 */
    public static String shareText(String report) {
        return "请帮我解读这份手机电池体检数据：有没有异常、需要注意什么、下一步怎么查。"
                + "数据由 App 在本机采集，不含个人信息。\n\n" + report;
    }

    // ---------------- 规则 ----------------

    private static String tempRead(float c, boolean charging) {
        if (charging) {
            if (c < 35) return "温度 " + f1(c) + " ℃：充电时算凉快，状态很好";
            if (c < 40) return "温度 " + f1(c) + " ℃：充电时正常，超过 40 ℃ 才需要留意";
            if (c < 45) return "温度 " + f1(c) + " ℃：偏热，建议摘壳、别边充边玩";
            return "温度 " + f1(c) + " ℃：过热，建议先拔掉充电器";
        }
        if (c < 35) return "温度 " + f1(c) + " ℃：正常";
        if (c < 42) return "温度 " + f1(c) + " ℃：偏热，后台可能有应用在跑";
        return "温度 " + f1(c) + " ℃：烫手，注意散热环境";
    }

    private static List<String> advises(Snapshot s, float watt, boolean hasTemp) {
        List<String> out = new ArrayList<>();
        if (s.charging) {
            if (!Float.isNaN(watt) && watt >= 25) {
                out.add("想更快：摘掉手机壳、别边充边玩，高功率下散热直接决定速度");
            }
            if (hasTemp && s.tempC >= 40) {
                out.add("先降温再充：高温下充电对电池的损耗比快充本身更大");
            }
            out.add("想耐用：日常让电量待在 20%–80%，少整夜满电插着");
        } else {
            if (!Float.isNaN(s.currentMa) && Math.abs(s.currentMa) > 1000) {
                out.add("当前耗电偏高，多半是亮屏 + 高负载；想省电可以清一下后台大应用");
            }
            if (hasTemp && s.tempC >= 42) {
                out.add("机身发烫时别充电，先停下来放到通风处");
            }
            out.add("长期保养：避免经常用到 5% 以下再充，深放电比勤充更伤电池");
        }
        out.add("这份判读基于阈值规则，不是医疗或检测仪器结论，仅供参考");
        return out;
    }

    private static String plugText(int plugged) {
        switch (plugged) {
            case BatteryManager.BATTERY_PLUGGED_USB:
                return "（USB）";
            case BatteryManager.BATTERY_PLUGGED_AC:
                return "（充电器）";
            case BatteryManager.BATTERY_PLUGGED_WIRELESS:
                return "（无线）";
            default:
                return "";
        }
    }

    // ---------------- 格式化 ----------------

    private static String f1(float v) {
        return String.format(Locale.US, "%.1f", v);
    }

    private static String f2(float v) {
        return String.format(Locale.US, "%.2f", v);
    }

    /** 毫秒 → "1 小时 03 分" / "23 分 41 秒" */
    private static String duration(long ms) {
        long total = Math.max(0, ms) / 1000;
        long h = total / 3600;
        long m = (total % 3600) / 60;
        long sec = total % 60;
        if (h > 0) {
            return h + " 小时 " + String.format(Locale.US, "%02d", m) + " 分";
        }
        if (m > 0) {
            return m + " 分 " + String.format(Locale.US, "%02d", sec) + " 秒";
        }
        return sec + " 秒";
    }

    /** 分钟 → "1 小时 20 分" / "25 分钟" */
    private static String minutes(int mins) {
        if (mins <= 0) {
            return "不到 1 分钟";
        }
        if (mins >= 60) {
            return (mins / 60) + " 小时 " + (mins % 60) + " 分";
        }
        return mins + " 分钟";
    }
}
