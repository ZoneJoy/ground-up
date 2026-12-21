#!/bin/bash
# Ground Up —— 不依赖 Gradle 的 APK 构建脚本（Linux arm64 / x86_64 都行）
#
# 需要：
#   JDK 17+（javac / java / zip）
#   aapt（aapt v1，Debian/Ubuntu 的 aapt 包或 build-tools 里的 aapt）
#   zipalign、apksigner（Debian/Ubuntu 同名包，或 build-tools）
#   ANDROID_JAR  Android SDK platform-34 的 android.jar
#   D8_JAR       build-tools 的 lib/d8.jar
#   KEYSTORE / KEY_ALIAS / KS_PASS / KEY_PASS  自有签名（不要提交进仓库）
set -euo pipefail
cd "$(dirname "$0")"

: "${ANDROID_JAR:?请设置 ANDROID_JAR（android-34 的 android.jar）}"
: "${D8_JAR:?请设置 D8_JAR（build-tools 的 lib/d8.jar）}"
: "${KEYSTORE:?请设置 KEYSTORE（签名 keystore 路径）}"
KEY_ALIAS="${KEY_ALIAS:-groundup}"
: "${KS_PASS:?请设置 KS_PASS（keystore 密码）}"
KEY_PASS="${KEY_PASS:-$KS_PASS}"
VERSION_CODE="${VERSION_CODE:-14}"
VERSION_NAME="${VERSION_NAME:-1.12.0}"

rm -rf build
mkdir -p build/classes build/dex build/assets/www
cp ../docs/index.html build/assets/www/index.html

echo "== javac =="
javac -source 8 -target 8 -nowarn -encoding UTF-8 \
  -bootclasspath "$ANDROID_JAR" -classpath "$ANDROID_JAR" \
  -d build/classes src/com/dsh/grades/MainActivity.java

echo "== d8 =="
java -cp "$D8_JAR" com.android.tools.r8.D8 --release --min-api 24 --lib "$ANDROID_JAR" \
  --output build/dex $(find build/classes -name '*.class')

echo "== aapt =="
aapt package -f -M AndroidManifest.xml -S res -A build/assets -I "$ANDROID_JAR" \
  --min-sdk-version 24 --target-sdk-version 34 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  -F build/app-unsigned.apk

cp build/dex/classes.dex build/classes.dex
(cd build && zip -q -j app-unsigned.apk classes.dex)

echo "== zipalign =="
zipalign -p -f 4 build/app-unsigned.apk build/app-aligned.apk

echo "== sign =="
apksigner sign --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" \
  --ks-pass "pass:$KS_PASS" --key-pass "pass:$KEY_PASS" \
  --min-sdk-version 24 --out build/ground-up.apk build/app-aligned.apk

echo "== verify =="
apksigner verify --print-certs build/ground-up.apk
echo "APK: android/build/ground-up.apk"
