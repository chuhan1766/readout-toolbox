# 读数工具箱

一个自用的安卓读数工具箱：电池/电流/充电时长/帧率监视 + 电池体检判读 + 悬浮窗，另附 13 个日常小工具（工具页可搜索、可长按收藏）。
纯公开 API，不 root、不上传数据、不做任何统计上报。

- 包名：`com.readout.toolbox`
- 当前版本：**8.3.0**（versionCode 18）
- 最低系统：Android 5.0（minSdk 21），targetSdk 34
- 安装包：`读数工具箱.apk`

## 目录结构

```
BatteryWatch/
├── AndroidManifest.xml          权限、页面、两个前台服务
├── build.sh                     一键构建（aapt2 → javac → d8 → zipalign → apksigner）
├── verify-signing.sh            签名体检：核对密钥库与各版本 APK 的证书指纹
├── .gitignore                   排除构建产物与全部签名材料
├── src/com/readout/toolbox/
│   ├── MainActivity.java        四标签容器：电池 / 帧率 / 工具 / 设置
│   ├── BatteryReport.java       电池体检报告：本地规则判读，不联网、不调模型
│   ├── CrashAdvisor.java        崩溃堆栈解读：常见异常翻成人话 + 定位到自己代码
│   ├── ShareUtil.java           分享 / 复制纯文本（系统分享面板，不指定应用）
│   ├── ToolRegistry.java         工具清单：工具页据此动态生成（加工具只改这里）
│   ├── ChargeMonitorActivity.java 充电监测：实时功率/温度 + 限流判读 + 曲线
│   ├── ChargeAdvisor.java        充电变慢的本地判读规则
│   ├── ChargeLog.java            充电采样落盘、最近一段读取、CSV 导出
│   ├── ChargeCurveView.java      功率/温度曲线自绘
│   ├── SwipeFrameLayout.java     标签页左右滑动切换（只观察不拦截触摸）
│   ├── FpsMeter.java            帧率采样（Choreographer vsync 计数）
│   ├── FpsGraphView.java        帧率历史曲线自绘
│   ├── CurrentMeter.java        电流环形缓冲采样
│   ├── CurrentGraphView.java    电流趋势曲线自绘
│   ├── SessionTimer.java        本次充电 / 使用时长，SharedPreferences 持久化
│   ├── OverlayService.java      悬浮窗前台服务，轻点循环 4 种显示模式
│   ├── ReminderService.java     番茄钟 / 久坐 45min / 喝水 60min 提醒
│   ├── Ui.java                  dp / tv / card / kvRow / header / page 等布局辅助
│   ├── Fmt.java                 数值与单位格式化
│   ├── Net.java                 TCP 握手测延迟、SSID 读取与清洗
│   ├── NetSpeedActivity.java    实时网速
│   ├── WifiActivity.java        网络诊断
│   ├── SensorActivity.java      传感器
│   ├── DeviceInfoActivity.java  设备信息
│   ├── NoiseActivity.java       噪音计
│   ├── FlashlightActivity.java  手电筒
│   ├── ScreenTestActivity.java  屏幕测试
│   ├── CompassActivity.java     指南针
│   ├── PomodoroActivity.java    番茄钟
│   ├── UsageStatsActivity.java  使用时长
│   ├── SettingsShortcutsActivity.java  设置快捷入口（含权限状态显示）
│   └── TextToolsActivity.java   文字工具箱（编解码 / 哈希 / 字数 / JSON）
├── res/layout/                  activity_main + page_battery/page_fps/page_tools/page_settings
├── res/drawable/                bg_card、bg_button、bar_level、dot_active、dot_inactive、ic_stat
├── res/anim/                    横滑切页动画
├── res/mipmap-*/               传统图标 ic_launcher 五档 + 自适应前景五档
├── res/mipmap-anydpi-v26/      自适应图标声明（安卓 8+）
├── releases/                    已发布的 APK（当前 8.3.0）
└── (构建产物不入库：build/、读数工具箱.apk 均在 .gitignore)
```

## 构建

云主机上无 Gradle，走手工工具链，依赖：

| 组件 | 路径 |
| --- | --- |
| JDK 17 | `~/jdk-17.0.13+11` |
| Android SDK | `~/android-sdk/sdk` |
| build-tools | `~/android-sdk/sdk/build-tools/34.0.0` |
| platform | `~/android-sdk/sdk/platforms/android-34` |

```bash
cd BatteryWatch
./build.sh                # 产出 ./读数工具箱.apk
./build.sh /tmp/test.apk  # 产出到指定路径
```

发版三步：改 `AndroidManifest.xml` 的 `versionCode` + `versionName` → `./build.sh` → 拷到项目根目录。

### 关于签名（重要）

这个仓库**不含任何密钥**——`*.jks`、`keystore.properties` 已在 `.gitignore` 里排除，作者自己的签名材料只做离线备份。要自己构建：

```bash
# 1. 生成你自己的密钥（换成你的口令）
keytool -genkeypair -v -keystore release.jks -alias readout \
  -keyalg RSA -keysize 4096 -validity 10950 -sigalg SHA384withRSA

# 2. 写 keystore.properties（与 build.sh 同级）
#    storeFile=release.jks / storePassword=... / keyAlias=readout / keyPassword=...

# 3. 把 build.sh 顶部的 PINNED_SHA256 换成你自己证书的 SHA-256
keytool -list -v -keystore release.jks -alias readout | grep SHA256
```

`build.sh` 自带双层指纹锁：开工前校验密钥指纹，签完再校验产物指纹，任一不符就中止并删除产物，不会产出"签错了、装不上"的包。日常体检跑 `./verify-signing.sh`。

## 权限与用途

| 权限 | 用途 |
| --- | --- |
| `SYSTEM_ALERT_WINDOW` | 悬浮窗 |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | 悬浮窗、提醒常驻 |
| `POST_NOTIFICATIONS` | 掉帧、充满、低电提醒 |
| `VIBRATE` | 提醒震动 |
| `INTERNET` / `ACCESS_NETWORK_STATE` | 测延迟、判断联网方式 |
| `ACCESS_WIFI_STATE` | WiFi 名称、信号强度、链接速率 |
| `ACCESS_FINE_LOCATION` | 读取 SSID（安卓 8.1+ 强制要求） |
| `RECORD_AUDIO` | 噪音计 |
| `CAMERA` | 手电筒 |
| `PACKAGE_USAGE_STATS` | 使用时长（需手动在系统设置授权） |

## 数据来源与精度说明

- **帧率**：`Choreographer` vsync 计数推算，是系统合成节拍近似值，不是游戏内帧率。真游戏帧率需 Shizuku / root 读 SurfaceFlinger，未做。
- **电流**：`BatteryManager.BATTERY_PROPERTY_CURRENT_NOW`，单位微安；正负方向各厂商不一致，UI 已标注。
- **功率**：`|电流| × 电压`，属估算值。
- **充电时长**：本次插电起算，随 SharedPreferences 持久化。
- **延迟**：TCP 握手耗时，主 `223.5.5.5:443`，失败退 `www.baidu.com:443`。安卓不允许普通应用发 ICMP，所以不走 ping。
- **网速**：`TrafficStats` 整机流量差值，分不出是哪个应用在用。
- **噪音**：麦克风 RMS 换算 `20*log10(rms/32767)+100`，未做校准，只作相对参考。
- **电池容量**：先用库仑计 `CHARGE_COUNTER` 反推，退回 `PowerProfile` 反射；两者都失败就按"未知"处理，报告中省略所有依赖容量的结论。
- **体检判读**：阈值规则（功率档位 / 温度区间 / C 率 / 估算时间），不是模型推理，结论可解释、可复查；判读不含预测，不联网。
- **SSID**：受系统隐私限制，需定位权限 + 系统定位开关同时开启，否则只能显示提示文案。
- **CIT 工程页**（`*#*#6485#*#*` 里的 MB_xx / MU_xx）是 MIUI 私有实现，普通 App 读不到，只能走公开 API。

## 发版注意

- **正式签名**：作者使用自签名证书（RSA 4096，有效期至 2056），密钥与口令只做离线备份、不入库。你要长期发版的话，务必自己生成一份并妥善备份：丢失密钥后就无法再给同一包名发更新，只能换包名重来。
- **换密钥的代价**：测试密钥签的旧包与正式密钥不通，首次装正式包需卸载重装一次，本地数据会清空；此后可正常覆盖升级。
- **指纹已冻结**：包名 `com.readout.toolbox` 与证书指纹固定写入 `build.sh`，用错密钥会被直接拦下，不会再签出签名不一致的包。
- **包名**：8.0 起由 `com.doubao.batterywatch` 改为 `com.readout.toolbox`，去掉他人商标，可公开分发。两者在系统里是两个独立 App，旧 7.x 不会自动升级，需手动卸载。
- **上架**：国内应用商店需要主体资质、软著或备案、隐私政策、工信部 App 备案；宣传文案避免使用"小米官方"等字样。
- 本工程只读取本机公开传感器与系统状态，不联网上传（`INTERNET` 仅用于测延迟），自用或给朋友安装无合规风险。

## 待办 / 可扩展方向

- [x] 耗电速率与预计可用时长（8.1 完成：库仑计 + `PowerProfile` 双路估算）
- [ ] 数据 CSV 导出
- [ ] 桌面小组件
- [ ] Shizuku 版真实游戏帧率
- [ ] 免打扰时段、悬浮窗透明度调节
- [ ] 微调图标、设置页补作者信息与简介
- [x] 换中性包名 + 正式签名（8.0 已完成）
- [ ] 隐私说明页（不采集、不上传）

## 版本记录

见 [CHANGELOG.md](CHANGELOG.md)。