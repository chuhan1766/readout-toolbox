package com.readout.toolbox;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 充电记录：按时间往文件里追加采样点（掉电、杀进程都不丢），
 * 并提供"最近一次充电"的读取与 CSV 导出。
 * 只存本机应用私有目录，不上传。
 */
public final class ChargeLog {

    public static final class Sample {
        public final long t;
        public final int level;
        public final int currentMa;
        public final int voltageMv;
        public final int tempTenth;

        public Sample(long t, int level, int currentMa, int voltageMv, int tempTenth) {
            this.t = t;
            this.level = level;
            this.currentMa = currentMa;
            this.voltageMv = voltageMv;
            this.tempTenth = tempTenth;
        }

        public float powerW() {
            return Math.abs(currentMa) * voltageMv / 1000f / 1000f;
        }

        public float tempC() {
            return tempTenth / 10f;
        }
    }

    public static final class Session {
        public long startMs;
        public int startLevel;
        public final List<Sample> samples = new ArrayList<>();

        public boolean isEmpty() {
            return samples.isEmpty();
        }

        public float peakPowerW() {
            float max = 0;
            for (Sample s : samples) {
                max = Math.max(max, s.powerW());
            }
            return max;
        }

        public float avgPowerW() {
            if (samples.isEmpty()) {
                return 0;
            }
            float sum = 0;
            for (Sample s : samples) {
                sum += s.powerW();
            }
            return sum / samples.size();
        }

        public float maxTempC() {
            float max = 0;
            for (Sample s : samples) {
                max = Math.max(max, s.tempC());
            }
            return max;
        }

        public long durationMs() {
            if (samples.size() < 2) {
                return 0;
            }
            return samples.get(samples.size() - 1).t - samples.get(0).t;
        }
    }

    private static final String FILE_NAME = "charge_log.csv";
    private static final long MIN_GAP_MS = 1800;
    private static final long MAX_FILE_BYTES = 1500 * 1024;
    private static final int MAX_POINTS = 6000;

    private static long lastWriteMs;

    private ChargeLog() {
    }

    private static File file(Context c) {
        return new File(c.getFilesDir(), FILE_NAME);
    }

    /** 开始一段新记录（插上充电器时调用一次） */
    public static synchronized void startSession(Context c, int level) {
        File f = file(c);
        if (f.length() > MAX_FILE_BYTES) {
            // 文件太大，直接换一份新的，别让读取越来越慢
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
        append(f, "#S," + System.currentTimeMillis() + "," + level + "\n");
        lastWriteMs = 0;
    }

    /** 追加一个采样点，内部按最小间隔节流 */
    public static synchronized void append(Context c, int level, int currentMa, int voltageMv, int tempTenth) {
        long now = System.currentTimeMillis();
        if (now - lastWriteMs < MIN_GAP_MS) {
            return;
        }
        lastWriteMs = now;
        append(file(c), now + "," + level + "," + currentMa + "," + voltageMv + "," + tempTenth + "\n");
    }

    private static void append(File f, String line) {
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(f, true);
            out.write(line.getBytes("UTF-8"));
        } catch (IOException ignored) {
            // 写不进去也不能影响主界面刷新
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    /** 最近一次充电记录（文件末尾那段） */
    public static Session lastSession(Context c) {
        Session s = new Session();
        File f = file(c);
        if (!f.exists()) {
            return s;
        }
        List<Sample> all = new ArrayList<>();
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(f));
            String line;
            while ((line = r.readLine()) != null) {
                if (line.startsWith("#S,")) {
                    // 遇到新的充电段，之前的丢掉
                    s.startMs = 0;
                    s.startLevel = 0;
                    all.clear();
                    String[] p = line.split(",");
                    if (p.length >= 3) {
                        s.startMs = parseLong(p[1]);
                        s.startLevel = parseInt(p[2]);
                    }
                    continue;
                }
                String[] p = line.split(",");
                if (p.length < 5) {
                    continue;
                }
                all.add(new Sample(parseLong(p[0]), parseInt(p[1]),
                        parseInt(p[2]), parseInt(p[3]), parseInt(p[4])));
            }
        } catch (Exception ignored) {
        } finally {
            if (r != null) {
                try {
                    r.close();
                } catch (IOException ignored) {
                }
            }
        }
        int from = Math.max(0, all.size() - MAX_POINTS);
        s.samples.addAll(all.subList(from, all.size()));
        return s;
    }

    public static void clear(Context c) {
        //noinspection ResultOfMethodCallIgnored
        file(c).delete();
        lastWriteMs = 0;
    }

    /** 导出 CSV 到应用外部目录，返回文件；失败返回 null */
    public static File exportCsv(Context c) {
        Session s = lastSession(c);
        if (s.isEmpty()) {
            return null;
        }
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date());
        File dir = c.getExternalFilesDir(null);
        if (dir == null) {
            dir = c.getFilesDir();
        }
        File out = new File(dir, "充电记录-" + stamp + ".csv");
        FileOutputStream os = null;
        try {
            os = new FileOutputStream(out);
            StringBuilder sb = new StringBuilder();
            sb.append("时间,相对秒数,电量(%),电流(mA),电压(mV),功率(W),温度(℃)\n");
            long base = s.samples.get(0).t;
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
            for (Sample p : s.samples) {
                sb.append(f.format(new Date(p.t))).append(',')
                        .append((p.t - base) / 1000).append(',')
                        .append(p.level).append(',')
                        .append(p.currentMa).append(',')
                        .append(p.voltageMv).append(',')
                        .append(String.format(Locale.US, "%.2f", p.powerW())).append(',')
                        .append(String.format(Locale.US, "%.1f", p.tempC())).append('\n');
            }
            os.write(sb.toString().getBytes("UTF-8"));
            return out;
        } catch (IOException e) {
            return null;
        } finally {
            if (os != null) {
                try {
                    os.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    /** 纯文本小结，用于分享 */
    public static String summary(Session s) {
        if (s.isEmpty()) {
            return "";
        }
        Sample first = s.samples.get(0);
        Sample last = s.samples.get(s.samples.size() - 1);
        SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm", Locale.US);
        return "读数工具箱 · 充电记录\n"
                + "开始：" + f.format(new Date(first.t)) + "（" + first.level + "%）\n"
                + "结束：" + f.format(new Date(last.t)) + "（" + last.level + "%）\n"
                + "时长：" + (s.durationMs() / 60000) + " 分钟，采样 " + s.samples.size() + " 个点\n"
                + "峰值功率：" + String.format(Locale.US, "%.1f", s.peakPowerW()) + " W\n"
                + "平均功率：" + String.format(Locale.US, "%.1f", s.avgPowerW()) + " W\n"
                + "最高温度：" + String.format(Locale.US, "%.1f", s.maxTempC()) + " ℃\n"
                + "\n想让我判断这段充电慢在哪，把这段文字发给我就行。";
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }
}
