package com.readout.toolbox;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 崩溃堆栈解读：把常见的安卓异常翻译成「一句话结论 + 最可能的原因 + 怎么修」。
 *
 * 同样是本地规则，不联网。规则只覆盖这个工程和自己的崩溃里真正常见的类型，
 * 没命中就给通用排查三步，不硬编。
 */
public final class CrashAdvisor {

    private static final Pattern OUR_FRAME =
            Pattern.compile("at (com\\.readout\\.toolbox\\.[A-Za-z0-9_$.]+\\([A-Za-z0-9_]+\\.java:\\d+\\))");

    public static final class Advice {
        public String headline = "";
        public String cause = "";
        public String action = "";
        public String location = "";
        public boolean matched;

        /** 给界面/分享用的多行文本 */
        public String toText() {
            StringBuilder sb = new StringBuilder();
            sb.append("【判读】").append(headline).append('\n');
            if (!cause.isEmpty()) {
                sb.append("最可能的原因：").append(cause).append('\n');
            }
            if (!action.isEmpty()) {
                sb.append("怎么查：").append(action).append('\n');
            }
            if (!location.isEmpty()) {
                sb.append("自己的代码停在：").append(location);
            } else {
                sb.append("堆栈里没有本 App 的代码帧，问题多半在系统或框架层");
            }
            return sb.toString();
        }
    }

    private CrashAdvisor() {
    }

    public static Advice analyze(String trace) {
        Advice a = new Advice();
        String text = trace == null ? "" : trace;
        String lower = text.toLowerCase();

        a.location = firstOurFrame(text);

        if (contains(lower, "classnotfoundexception", "noclassdeffounderror")) {
            a.matched = true;
            a.headline = "类找不到：某个类没进包，或名字写错了";
            a.cause = "布局或清单里的自定义控件类名与实际包名不一致，多发生在改包名之后（8.0 踩过一次）";
            a.action = "全局搜 res/ 和 AndroidManifest.xml 里的旧包名；build.sh 的包名一致性检查通过就不会有这个问题";
        } else if (contains(lower, "resources$notfoundexception")) {
            a.matched = true;
            a.headline = "资源找不到：代码引用了不存在的布局 / 图片 / 字符串";
            a.cause = "资源被删掉或改名，但代码里的 R.xxx 还指着旧 id";
            a.action = "看堆栈里的资源 id，对照 res/ 目录确认文件是否还在";
        } else if (contains(lower, "inflateexception")) {
            a.matched = true;
            a.headline = "布局解析失败：XML 本身有问题";
            a.cause = "自定义控件的全类名写错、自定义属性没声明、或布局里用了不支持的标签";
            a.action = "打开报错的那个 layout，检查自定义 View 的包名与构造方法（Context, AttributeSet）";
        } else if (contains(lower, "nullpointerexception")) {
            a.matched = true;
            a.headline = "空指针：拿到的对象是 null 就直接用了";
            a.cause = "findViewById 没找到控件、服务还没起来、或异步回调晚于页面销毁";
            a.action = "按下面的行号查那个变量，确认它在使用前一定被赋值；页面销毁后别再回调 UI";
        } else if (contains(lower, "securityexception", "permissiondenial")) {
            a.matched = true;
            a.headline = "权限被拒：系统不让做这件事";
            a.cause = "没申请该权限，或申请了但被系统/厂商拦下（HyperOS 对非商店来源应用更严）";
            a.action = "确认清单已声明、运行时已申请；被系统拦截时给引导页并提示用 adb appops 授权";
        } else if (contains(lower, "outofmemoryerror")) {
            a.matched = true;
            a.headline = "内存不够：一次性加载的东西太大";
            a.cause = "大图未压缩、大数组、或长生命周期的集合一直涨";
            a.action = "检查图片采样率与缓存上限；用 inSampleSize 降采样";
        } else if (contains(lower, "networkonmainthreadexception")) {
            a.matched = true;
            a.headline = "主线程做了网络请求";
            a.cause = "Android 3.0 起禁止主线程联网，DNS 解析也算";
            a.action = "把请求放进子线程或线程池，结果回主线程再更新 UI";
        } else if (contains(lower, "activitynotfoundexception")) {
            a.matched = true;
            a.headline = "找不到要打开的页面";
            a.cause = "AndroidManifest.xml 里没声明这个 Activity，或隐式 Intent 没有匹配的应用";
            a.action = "检查清单声明；跳转系统设置时用 try/catch 兜底";
        } else if (contains(lower, "badtokenexception")) {
            a.matched = true;
            a.headline = "窗口令牌失效：悬浮窗加不上去";
            a.cause = "悬浮窗权限被撤销，或 Activity 已销毁还在往上加 View";
            a.action = "加窗前先查 Settings.canDrawOverlays，失败就停服务并提示重新授权";
        } else if (contains(lower, "illegalstateexception")) {
            a.matched = true;
            a.headline = "状态不对：在错误时机调用了方法";
            a.cause = "服务已停止、Fragment 已 detached、或重复初始化";
            a.action = "按行号确认调用前的状态判断是否齐全";
        } else if (contains(lower, "arrayindexoutofbounds", "indexoutofboundsexception", "stringindexoutofbounds")) {
            a.matched = true;
            a.headline = "下标越界：索引超出数组/列表长度";
            a.cause = "环形缓冲区的 count 与数组长度没对齐，或空列表直接取第 0 个";
            a.action = "取值前用 length / size 判断，遍历用增强 for";
        } else if (contains(lower, "stackoverflowerror")) {
            a.matched = true;
            a.headline = "栈溢出：递归没有出口";
            a.cause = "递归缺终止条件，或布局无限嵌套";
            a.action = "检查递归出口；布局层级过深也会触发";
        } else if (contains(lower, "concurrentmodificationexception")) {
            a.matched = true;
            a.headline = "边遍历边改集合";
            a.cause = "在 for-each 里 remove/add 同一个集合";
            a.action = "改用 Iterator.remove 或先拷贝一份再遍历";
        } else if (contains(lower, "deadobjectexception")) {
            a.matched = true;
            a.headline = "系统服务断了";
            a.cause = "binder 对端进程被杀，常见于系统内存紧张后";
            a.action = "捕获后重建连接，别让它冒到顶层";
        } else if (contains(lower, "unsatisfiedlinkerror")) {
            a.matched = true;
            a.headline = "so 库没加载上";
            a.cause = "ABI 不匹配，或 so 没打进包里";
            a.action = "确认 jniLibs 的 ABI 目录与目标机型一致";
        } else if (contains(lower, "verifyerror", "incompatibleclasschangeerror", "nosuchmethoderror")) {
            a.matched = true;
            a.headline = "编译产物与运行环境对不上";
            a.cause = "用了高于 minSdk 的 API 却没做版本判断，或依赖版本冲突";
            a.action = "用 Build.VERSION.SDK_INT 包住新 API；确认 d8 只打了一份类";
        }

        if (!a.matched) {
            a.headline = "没命中已知模式，按通用三步查";
            a.action = "① 看第一行异常名与 message；② 找下面定位到的自己代码；③ 复制整段分享给 AI 或贴给我";
        }
        return a;
    }

    /** 堆栈里第一处属于本 App 的帧，形如 MainActivity.onCreate(MainActivity.java:120) */
    private static String firstOurFrame(String trace) {
        Matcher m = OUR_FRAME.matcher(trace);
        if (m.find()) {
            return m.group(1);
        }
        return "";
    }

    private static boolean contains(String lower, String... keys) {
        for (String k : keys) {
            if (lower.contains(k)) {
                return true;
            }
        }
        return false;
    }

    /** 频次统计用：最近几次崩溃都命中同一模式时，说明是同一个 bug 反复出现（暂未在界面展示，留给后续） */
    static Map<String, Integer> histogram(String[] traces) {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (String t : traces) {
            String h = analyze(t).headline;
            Integer old = map.get(h);
            map.put(h, old == null ? 1 : old + 1);
        }
        return map;
    }
}
