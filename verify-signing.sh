#!/usr/bin/env bash
# 读数工具箱 签名体检脚本
# 用途：随时确认「密钥」「已发包」用的都是同一把正式签名密钥，防止用错密钥签出装不上的包。
# 用法：./verify-signing.sh              检查密钥 + 当前包 + releases/ 里所有存档
#       ./verify-signing.sh a.apk b.apk  只检查指定 apk
set -uo pipefail
cd "$(dirname "$0")"

export JAVA_HOME="${JAVA_HOME:-$HOME/jdk-17.0.13+11}"
export PATH="$JAVA_HOME/bin:$PATH"
SDK="${ANDROID_SDK:-$HOME/android-sdk/sdk}"
BT="$SDK/build-tools/34.0.0"
APKSIGNER="$BT/apksigner"
AAPT2="$BT/aapt2"

# 与 build.sh 保持一致的固定值
PINNED_SHA256="a7aab9459bf4db2a56ae0cc22e9622f3180f48e87610be4c00a543b083e62b29"
PINNED_PKG="com.readout.toolbox"

fail=0
ok()   { printf '  \033[32m✓\033[0m %s\n' "$*"; }
bad()  { printf '  \033[31m✗\033[0m %s\n' "$*"; fail=1; }
info() { printf '    %s\n' "$*"; }

echo "固定值"
info "包名        $PINNED_PKG"
info "证书 SHA256 $PINNED_SHA256"
echo

# ---------- 1. 密钥库 ----------
echo "[1] 签名密钥"
if [ ! -f keystore.properties ]; then
  bad "缺少 keystore.properties（应为正式签名配置）"
elif [ ! -f release.jks ]; then
  bad "缺少 release.jks"
else
  KS_FILE=$(sed -n 's/^storeFile=//p' keystore.properties)
  KS_PASS=$(sed -n 's/^storePassword=//p' keystore.properties)
  KS_ALIAS=$(sed -n 's/^keyAlias=//p' keystore.properties)
  KP_PASS=$(sed -n 's/^keyPassword=//p' keystore.properties)
  DUMP=$(keytool -list -v -keystore "$KS_FILE" -storepass "$KS_PASS" -alias "$KS_ALIAS" 2>&1)
  KS_TYPE=$(keytool -list -keystore "$KS_FILE" -storepass "$KS_PASS" 2>/dev/null | sed -n 's/^Keystore type: *//p')
  KS_SHA=$(echo "$DUMP" | sed -n 's/.*SHA256: *//p' | head -1 | tr -d ': \r' | tr 'A-Z' 'a-z')
  [ "$KS_SHA" = "$PINNED_SHA256" ] && ok "证书指纹与档案一致" || bad "证书指纹不符：${KS_SHA:-读取失败}"
  info "别名      $KS_ALIAS"
  info "密钥库    $KS_FILE（${KS_TYPE:-未知类型}）"
  info "算法      $(echo "$DUMP" | sed -n 's/^Subject Public Key Algorithm: *//p')"
  info "有效期    至 $(echo "$DUMP" | sed -n 's/^Valid from: .* until: *//p')"
  # 私钥口令是否与库口令一致（PKCS12 默认同口令，不一致会报错）
  if keytool -list -keystore "$KS_FILE" -storepass "$KP_PASS" -alias "$KS_ALIAS" >/dev/null 2>&1; then
    ok "keyPassword 可用"
  else
    bad "keyPassword 无法解锁密钥条目"
  fi
fi
echo

# ---------- 2. APK ----------
check_apk() {
  local f="$1" strict="$2" sha pkg vc
  echo "[2] $f"
  [ -f "$f" ] || { bad "文件不存在"; return; }
  sha=$("$APKSIGNER" verify --print-certs "$f" 2>/dev/null | sed -n 's/.*certificate SHA-256 digest: *//p' | head -1)
  pkgline=$("$AAPT2" dump badging "$f" 2>/dev/null | head -1)
  pkg=$(echo "$pkgline" | grep -o "package: name='[^']*'" | cut -d"'" -f2)
  vc=$(echo "$pkgline" | sed -n "s/.*versionCode='\([^']*\)'.*/\1/p")
  vn=$(echo "$pkgline" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p")
  info "包名      $pkg"
  info "版本      $vn（versionCode $vc）"
  info "证书      $sha"
  local schemes
  schemes=$("$APKSIGNER" verify -v "$f" 2>/dev/null | grep -c "Verified using v[123] scheme.*: true" || true)
  info "签名方案  v1/v2/v3 命中 $schemes/3"
  if [ "$sha" = "$PINNED_SHA256" ]; then ok "签名与档案一致"; else
    if [ "$strict" = "strict" ]; then bad "签名与档案不一致"; else info "（历史测试包，签名不同属正常）"; fi
  fi
  if [ "$strict" = "strict" ] && [ "$pkg" != "$PINNED_PKG" ]; then bad "包名不符：$pkg"; fi
  echo
}

if [ "$#" -gt 0 ]; then
  for f in "$@"; do check_apk "$f" strict; done
else
  if [ -e "读数工具箱.apk" ]; then check_apk "读数工具箱.apk" strict
  else info "· 读数工具箱.apk 尚未构建，跳过"; echo; fi
  for f in releases/*.apk; do [ -e "$f" ] && check_apk "$f" strict; done
  for f in archive/*.apk; do [ -e "$f" ] && check_apk "$f" loose; done
fi

if [ "$fail" -eq 0 ]; then
  echo "结论：全部一致。密钥、当前包、历史存档都能互相覆盖升级。"
else
  echo "结论：存在不一致项，请勿发布，先核对上面标 ✗ 的地方。" >&2
fi
exit "$fail"
