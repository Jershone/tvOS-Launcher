#!/bin/bash
# Builds assistant-app/build/ai-assistant.apk (standalone AI Assistant) with plain SDK tools.
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
BT="$SDK/build-tools/34.0.0"
JAR="$SDK/platforms/android-34/android.jar"
SRC=../src/com/techgenius/tvoslauncher

rm -rf build && mkdir -p build/gen build/classes build/dex

"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/linked.apk -I "$JAR" --manifest AndroidManifest.xml \
    --java build/gen --min-sdk-version 23 --target-sdk-version 34 \
    --version-code 1 --version-name 1.0.0 build/res.zip

javac -encoding UTF-8 --release 11 -classpath "$JAR" -d build/classes \
    $(find build/gen -name '*.java') \
    "$SRC/Assistant.java" "$SRC/AssistantOverlay.java" "$SRC/AssistantActivity.java" \
    "$SRC/PollinationsClient.java" "$SRC/UiAgentService.java"
"$BT/d8" --release --min-api 23 --lib "$JAR" --output build/dex $(find build/classes -name '*.class')
cp build/linked.apk build/unsigned.apk
(cd build/dex && zip -q ../unsigned.apk classes.dex)

"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk

KS=debug.keystore
if [ ! -f "$KS" ]; then
    keytool -genkeypair -keystore "$KS" -storepass android -keypass android -alias debug \
        -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=AI Assistant debug" >/dev/null
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
    --out build/ai-assistant.apk build/aligned.apk

echo "Built build/ai-assistant.apk"
