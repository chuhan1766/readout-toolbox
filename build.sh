#!/usr/bin/env bash
# 读数工具箱 一键构建脚本
# 用法：./build.sh            输出到 ./读数工具箱.apk
#       ./build.sh /tmp/a.apk 输出到指定路径
# 发版前：release.jks + keystore.properties 需与本脚本同级（见「正式签名密钥.zip」）
set -euo pipefail
cd "$(dirname "$0")"

# ===== 签名指纹固定值（永久，禁止修改）=====
# 读数工具箱正式签名证书 SHA-256。任何一次构建若与它不符，说明用错了密钥，脚本会直接中止。
# 详见 签名档案.md —— 包名 com.readout.toolbox 与该证书一经发布即冻结。
PINNED_SHA256="a7aab9459bf4db2a56ae0cc22e9622f3180f48e87610be4c00a543b083e62b29"

export JAVA_HOME="${JAVA_HOME:-$HOME/jdk-17.0.13+11}"
export PATH="$JAVA_HOME/bin:$PATH"

SDK="${ANDROID_SDK:-$HOME/android-sdk/sdk}"
BT="$SDK/build-tools/34.0.0"
PLATFORM="$SDK/platforms/android-34"
OUT="${1:-读数工具箱.apk}"
mkdir -p "$(dirname "$OUT")"

for f in "$BT/aapt2" "$BT/d8" "$BT/zipalign" "$BT/apksigner" "$PLATFORM/android.jar"; do
  [ -e "$f" ] || { echo "缺少构建依赖：$f"; exit 1; }
done

# 签名密钥前置检查：配置或密钥缺失时立刻中文报错，别拖到第 6 步才抛 apksigner 的 Java 堆栈
# 只认 keystore.properties + 其中声明的密钥，不存在任何"退回测试密钥"的兜底路径
KS_FILE="release.jks"; KS_ALIAS="readout"; KS_PASS=""; KP_PASS=""
if [ -f keystore.properties ]; then
  KS_FILE=$(sed -n 's/^storeFile=//p' keystore.properties)
  KS_PASS=$(sed -n 's/^storePassword=//p' keystore.properties)
  KS_ALIAS=$(sed -n 's/^keyAlias=//p' keystore.properties)
  KP_PASS=$(sed -n 's/^keyPassword=//p' keystore.properties)
else
  cat >&2 <<'EOF'

错误：找不到 keystore.properties，构建中止。
请把正式签名配置放回本目录（与 build.sh 同级），其中包含 storeFile / storePassword /
keyAlias / keyPassword 四项。脚本不会退回任何测试密钥，也不会签出不能覆盖升级的包。
EOF
  exit 1
fi
if [ ! -f "$KS_FILE" ]; then
  cat >&2 <<'EOF'

错误：找不到签名密钥文件，构建中止。
正式发版请先把「正式签名密钥.zip」里的 release.jks 和 keystore.properties
解压到本目录（与 build.sh 同级），再执行 ./build.sh。
两个文件必须配对使用：缺 jks 签不了名，缺 properties 会退回测试密钥签出不能升级的包。
EOF
  echo "      当前配置指向：${KS_FILE}" >&2
  exit 1
fi
echo "签名密钥：$KS_FILE（alias: $KS_ALIAS）"

# 密钥指纹校验：这把密钥必须是正式签名密钥，否则签出来的包覆盖不了线上版本
KS_SHA=$("$JAVA_HOME/bin/keytool" -list -v -keystore "$KS_FILE" -storepass "$KS_PASS" \
          -alias "$KS_ALIAS" 2>/dev/null | sed -n 's/.*SHA256: *//p' | head -1 | tr -d ': \r' | tr 'A-Z' 'a-z')
if [ "$KS_SHA" != "$PINNED_SHA256" ]; then
  cat >&2 <<EOF

错误：当前密钥不是正式签名密钥，构建中止。
  密钥文件：$KS_FILE
  证书指纹：${KS_SHA:-读取失败}
  应为：    $PINNED_SHA256
用测试密钥（keystore.jks）签出的包与线上版本签名不同，装不上也升不了级。
请确认 release.jks + keystore.properties 是正式那一份。
EOF
  exit 1
fi
echo "      证书指纹校验通过（与签名档案一致）"

VER_NAME=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml | head -1)
VER_CODE=$(sed -n 's/.*android:versionCode="\([^"]*\)".*/\1/p' AndroidManifest.xml | head -1)

# 包名一致性检查：清单、java、布局里的自定义控件类名必须统一，漏一处就会运行时 ClassNotFound
PKG=$(sed -n 's/.*package="\([^"]*\)".*/\1/p' AndroidManifest.xml | head -1)
echo "包名：$PKG"
STALE=$(grep -rln "com\.doubao" src res AndroidManifest.xml 2>/dev/null || true)
if [ -n "$STALE" ]; then
  echo "错误：以下文件还残留旧包名 com.doubao，会在运行时 ClassNotFound："
  echo "$STALE"
  exit 1
fi
echo "构建 读数工具箱 v$VER_NAME（versionCode $VER_CODE）"

rm -rf build
mkdir -p build/compiled build/gen build/classes build/dex

echo "[1/6] 编译资源"
"$BT/aapt2" compile --dir res -o build/compiled/res.zip

echo "[2/6] 链接资源 + 生成 R.java"
"$BT/aapt2" link -o build/base.apk -I "$PLATFORM/android.jar" \
  --manifest AndroidManifest.xml -R build/compiled/res.zip \
  --java build/gen --min-sdk-version 21 --target-sdk-version 34 --auto-add-overlay

echo "[3/6] 编译 Java"
find build/gen src -name "*.java" > build/sources.txt
javac -nowarn -source 11 -target 11 -classpath "$PLATFORM/android.jar" \
  -d build/classes @build/sources.txt

echo "[4/6] 转 dex"
find build/classes -name "*.class" > build/classes.txt
"$BT/d8" --lib "$PLATFORM/android.jar" --min-api 21 --output build/dex @build/classes.txt

echo "[5/6] 合并 dex 进 apk"
python3 - <<'PY'
import shutil, zipfile
shutil.copy('build/base.apk', 'build/unsigned.apk')
with zipfile.ZipFile('build/unsigned.apk', 'a', zipfile.ZIP_DEFLATED) as z:
    z.write('build/dex/classes.dex', 'classes.dex')
PY
"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk

echo "[6/6] 签名"
"$BT/apksigner" sign --ks "$KS_FILE" --ks-key-alias "$KS_ALIAS" \
  --ks-pass "pass:$KS_PASS" --key-pass "pass:$KP_PASS" \
  --min-sdk-version 21 --out "$OUT" build/aligned.apk
"$BT/apksigner" verify "$OUT"

# 产物指纹校验：签完再查一遍，防止签名参数被改动
OUT_SHA=$("$BT/apksigner" verify --print-certs "$OUT" | sed -n 's/.*certificate SHA-256 digest: *//p' | head -1)
if [ "$OUT_SHA" != "$PINNED_SHA256" ]; then
  echo "错误：产物签名证书不符合签名档案，已删除该包。" >&2
  echo "  实际：$OUT_SHA" >&2
  echo "  应为：$PINNED_SHA256" >&2
  rm -f "$OUT"
  exit 1
fi
echo "      产物签名校验通过"

echo
echo "完成：$OUT"
ls -l "$OUT"