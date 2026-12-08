#!/usr/bin/env bash
# 不依赖 Gradle 的极简打包脚本：aapt2 + javac + d8 + zipalign + apksigner
# 用法：SDK=/path/to/sdk ./build.sh
#   SDK 目录下需有 android-15/（build-tools 35.0.1 解压出来的）和 android-35/android.jar
#   签名密钥默认读 ./release.keystore（不入库，务必自己备份，丢了就无法覆盖更新已安装的 App）
set -euo pipefail
cd "$(dirname "$0")"

SDK=${SDK:?请设置 SDK 目录}
BT="$SDK/android-15"
JAR="$SDK/android-35/android.jar"
KS=${KEYSTORE:-release.keystore}
KS_PASS=${KS_PASS:-qsnacl-hq}
VERSION_CODE=${VERSION_CODE:-1}
VERSION_NAME=${VERSION_NAME:-1.0.0}
OUT=build

rm -rf "$OUT" && mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

"$BT/aapt2" compile --dir res -o "$OUT/res.zip"
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml -o "$OUT/unsigned.apk" \
  --java "$OUT/gen" --min-sdk-version 24 --target-sdk-version 34 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" "$OUT/res.zip"

javac -nowarn --release 11 -classpath "$JAR" -d "$OUT/classes" \
  $(find src "$OUT/gen" -name '*.java') 2>&1 | grep -v '^Picked up' || true
"$BT/d8" --release --min-api 24 --lib "$JAR" --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')

cp "$OUT/unsigned.apk" "$OUT/app.apk"
(cd "$OUT/dex" && zip -q -j ../app.apk classes.dex)
"$BT/zipalign" -f -p 4 "$OUT/app.apk" "$OUT/aligned.apk"

if [ ! -f "$KS" ]; then
  keytool -genkeypair -v -keystore "$KS" -alias qsnacl -keyalg RSA -keysize 2048 -validity 36500 \
    -storepass "$KS_PASS" -keypass "$KS_PASS" -dname "CN=QSNACL HQ, O=QSNACL, C=CN" 2>&1 | grep -v '^Picked up' || true
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass "pass:$KS_PASS" --ks-key-alias qsnacl \
  --out "$OUT/QSNACL-$VERSION_NAME.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify --print-certs "$OUT/QSNACL-$VERSION_NAME.apk" | head -3
ls -la "$OUT/QSNACL-$VERSION_NAME.apk"
