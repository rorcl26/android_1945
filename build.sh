#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")" && pwd)"
ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"
ANDROID_JAR="${ANDROID_HOME}/platforms/android-28/android.jar"
BUILD_DIR="${ROOT_DIR}/build"
DIST_DIR="${ROOT_DIR}/dist"

# 簽章金鑰：預設存於專案根目錄（已加入 .gitignore），存在即沿用以便覆蓋安裝升級
KEYSTORE="${KEYSTORE_PATH:-${ROOT_DIR}/warspace1945.jks}"
KEY_ALIAS="${KEYSTORE_ALIAS:-warspace1945}"
KEYSTORE_PASS="${KEYSTORE_PASS:-android1945}"
KEY_PASS="${KEY_PASS:-${KEYSTORE_PASS}}"

APK_UNSIGNED="${BUILD_DIR}/app-unsigned.apk"
APK_ALIGNED="${BUILD_DIR}/app-aligned.apk"
APK_SIGNED="${DIST_DIR}/1945-II-WarSpace-Android9.apk"

AAPT="$(command -v aapt || echo "${ANDROID_HOME}/build-tools/30.0.3/aapt")"
ZIPALIGN="$(command -v zipalign || echo "${ANDROID_HOME}/build-tools/30.0.3/zipalign")"
D8_JAR="${ANDROID_HOME}/build-tools/30.0.3/lib/d8.jar"
APKSIGNER_JAR="${ANDROID_HOME}/build-tools/30.0.3/lib/apksigner.jar"

rm -rf "${BUILD_DIR}" "${DIST_DIR}"
mkdir -p "${BUILD_DIR}/test_classes" "${BUILD_DIR}/gen" "${BUILD_DIR}/classes" "${BUILD_DIR}/dex" "${BUILD_DIR}/res_flat" "${DIST_DIR}"

echo "=== [1/6] 執行核心邏輯與單手觸控自動化測試 ==="
javac --release 8 -encoding UTF-8 -d "${BUILD_DIR}/test_classes" \
  "${ROOT_DIR}/src/com/warspace1945/GameConfig.java" \
  "${ROOT_DIR}/src/com/warspace1945/Entities.java" \
  "${ROOT_DIR}/src/com/warspace1945/TouchController.java" \
  "${ROOT_DIR}/src/com/warspace1945/ParticleSystem.java" \
  "${ROOT_DIR}/src/com/warspace1945/WaveSpawner.java" \
  "${ROOT_DIR}/src/com/warspace1945/GameEngine.java" \
  "${ROOT_DIR}/test/GameEngineTest.java"
java -cp "${BUILD_DIR}/test_classes" com.warspace1945.GameEngineTest

echo "=== [2/6] 編譯 Android 9 (API 28) 資源與 13 組 4K 實境背景 ==="
"${AAPT}" package -f -m \
  -J "${BUILD_DIR}/gen" \
  -M "${ROOT_DIR}/AndroidManifest.xml" \
  -S "${ROOT_DIR}/res" \
  -A "${ROOT_DIR}/assets" \
  -0 webp \
  -I "${ANDROID_JAR}" \
  -F "${APK_UNSIGNED}"

echo "=== [3/6] 編譯 Android Java 程式碼 (Target Java 8 / API 28) ==="
javac -source 1.8 -target 1.8 -encoding UTF-8 -Xlint:deprecation \
  -classpath "${ANDROID_JAR}" \
  -d "${BUILD_DIR}/classes" \
  "${ROOT_DIR}"/src/com/warspace1945/*.java \
  "${BUILD_DIR}/gen/com/warspace1945/R.java"

echo "=== [4/6] 轉換 Dalvik DEX 位元碼 (min-api 24) ==="
CLASS_FILES=$(find "${BUILD_DIR}/classes" -name '*.class')
java -cp "${D8_JAR}" com.android.tools.r8.D8 --release --min-api 24 --lib "${ANDROID_JAR}" --output "${BUILD_DIR}/dex" ${CLASS_FILES}

echo "=== [5/6] 打包、對齊並簽署 Android 9 APK (v1 + v2) ==="
jar ufM "${APK_UNSIGNED}" -C "${BUILD_DIR}/dex" classes.dex
"${ZIPALIGN}" -f -p 4 "${APK_UNSIGNED}" "${APK_ALIGNED}"

if [[ ! -f "${KEYSTORE}" ]]; then
  echo "找不到既有金鑰，產生新的本機簽章金鑰：${KEYSTORE}"
  keytool -genkeypair -noprompt \
    -keystore "${KEYSTORE}" \
    -alias "${KEY_ALIAS}" \
    -keyalg RSA -keysize 2048 -validity 9125 \
    -storepass "${KEYSTORE_PASS}" -keypass "${KEY_PASS}" \
    -dname "CN=1945 WarSpace, OU=Mobile, O=IIWarSpace, L=Taipei, ST=TW, C=TW" >/dev/null 2>&1
else
  echo "沿用既有簽章金鑰：${KEYSTORE}"
fi

java -jar "${APKSIGNER_JAR}" sign \
  --ks "${KEYSTORE}" \
  --ks-key-alias "${KEY_ALIAS}" \
  --ks-pass "pass:${KEYSTORE_PASS}" \
  --key-pass "pass:${KEY_PASS}" \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --out "${APK_SIGNED}" \
  "${APK_ALIGNED}"

echo "=== [6/6] 驗證 APK 簽章、4K 圖資內嵌與 Android 9 相容性 ==="
java -jar "${APKSIGNER_JAR}" verify --verbose --min-sdk-version 24 --max-sdk-version 28 "${APK_SIGNED}"
"${AAPT}" dump badging "${APK_SIGNED}" | grep -E "package:|sdkVersion:|targetSdkVersion:|application-label:|launchable-activity:"
echo "內嵌 4K 實境圖資數量: $("${AAPT}" list "${APK_SIGNED}" | grep -c '^assets/bg_4k/bg_.*_4k\.webp$')"
ls -lh "${APK_SIGNED}"
