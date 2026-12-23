#!/bin/bash
set -e
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-$HOME/workspace/tools/jdk}"
export PATH=$JAVA_HOME/bin:$PATH
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/workspace/tools/android-sdk}}"
KOTLINC="${KOTLINC:-"$KOTLINC"}"
KOTLIN_STDLIB="${KOTLIN_STDLIB:-"$KOTLIN_STDLIB"}"
BT=$SDK/build-tools/34.0.0
AJ=$SDK/platforms/android-34/android.jar
ORT=app/libs/onnxruntime-android-classes.jar
rm -rf build-manual && mkdir -p build-manual/dex
"$KOTLINC" -cp $AJ:$ORT -jvm-target 17 -d build-manual/classes.jar $(find app/src/main/java -name '*.kt')
$BT/d8 --lib $AJ --min-api 28 --output build-manual/dex build-manual/classes.jar "$KOTLIN_STDLIB" $ORT
$BT/aapt2 compile --dir app/src/main/res -o build-manual/res.zip
$BT/aapt2 link -o build-manual/unsigned.apk -I $AJ --manifest app/src/main/AndroidManifest.xml -A app/src/main/assets --min-sdk-version 28 --target-sdk-version 33 --version-code 5 --version-name 0.5 build-manual/res.zip
cd build-manual
(cd dex && zip -q ../unsigned.apk classes.dex)
mkdir -p lib/arm64-v8a
cp ../app/src/main/jniLibs/arm64-v8a/libllama_tts.so lib/arm64-v8a/
zip -q -0 unsigned.apk lib/arm64-v8a/libllama_tts.so
cp ../app/src/main/jniLibs/arm64-v8a/libonnxruntime.so ../app/src/main/jniLibs/arm64-v8a/libonnxruntime4j_jni.so lib/arm64-v8a/
zip -q -9 unsigned.apk lib/arm64-v8a/libonnxruntime.so lib/arm64-v8a/libonnxruntime4j_jni.so
cd ..
$BT/zipalign -f -p 4 build-manual/unsigned.apk build-manual/aligned.apk
if [ ! -f debug.keystore ]; then keytool -genkeypair -keystore debug.keystore -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1; fi
$BT/apksigner sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android --out qwen-voice-0.5.apk build-manual/aligned.apk
$BT/apksigner verify --verbose qwen-voice-0.5.apk | head -8
$BT/aapt dump badging qwen-voice-0.5.apk | head -12
unzip -l qwen-voice-0.5.apk
ls -lh qwen-voice-0.5.apk
