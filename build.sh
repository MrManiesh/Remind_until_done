#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")" && pwd)"
SDK_JAR="${HOME}/.android-sdk/platforms/android-34/android.jar"
BUILD_DIR="${ROOT_DIR}/build"
GEN_DIR="${BUILD_DIR}/gen"
RES_ZIP_DIR="${BUILD_DIR}/res_compiled"
CLASSES_DIR="${BUILD_DIR}/classes"
TEST_CLASSES_DIR="${BUILD_DIR}/test_classes"
APK_DIR="${BUILD_DIR}/outputs/apk/debug"
KEYSTORE="${HOME}/.android/debug.keystore"

if [ ! -f "$SDK_JAR" ]; then
    echo "ERROR: Android SDK jar not found at $SDK_JAR"
    exit 1
fi

echo "==> Running unit tests..."
rm -rf "$TEST_CLASSES_DIR"
mkdir -p "$TEST_CLASSES_DIR"
javac --release 17 -d "$TEST_CLASSES_DIR" \
    "$ROOT_DIR"/app/src/test/java/org/json/*.java \
    "$ROOT_DIR"/app/src/main/java/com/reminduntildone/model/*.java \
    "$ROOT_DIR"/app/src/main/java/com/reminduntildone/logic/*.java \
    "$ROOT_DIR"/app/src/test/java/com/reminduntildone/LogicTests.java
java -cp "${TEST_CLASSES_DIR}" com.reminduntildone.LogicTests

echo "==> Cleaning APK build directory..."
rm -rf "$BUILD_DIR/gen" "$BUILD_DIR/res_compiled" "$BUILD_DIR/classes" "$BUILD_DIR/dex" "$APK_DIR"
mkdir -p "$GEN_DIR" "$RES_ZIP_DIR" "$CLASSES_DIR" "$BUILD_DIR/dex" "$APK_DIR"

echo "==> Compiling resources with aapt2..."
aapt2 compile --dir "$ROOT_DIR/app/src/main/res" -o "$RES_ZIP_DIR/res.zip"

echo "==> Linking resources & generating R.java..."
aapt2 link \
    -o "$BUILD_DIR/resources.ap_" \
    -I "$SDK_JAR" \
    --manifest "$ROOT_DIR/app/src/main/AndroidManifest.xml" \
    --java "$GEN_DIR" \
    --min-sdk-version 26 \
    --target-sdk-version 34 \
    --version-code 4 \
    --version-name "1.3.0" \
    -R "$RES_ZIP_DIR/res.zip" \
    --auto-add-overlay

echo "==> Compiling Java sources..."
mapfile -t JAVA_FILES < <(find "$ROOT_DIR/app/src/main/java" "$GEN_DIR" -name "*.java" | sort)
javac --release 17 \
    -Xlint:-deprecation \
    -classpath "$SDK_JAR" \
    -d "$CLASSES_DIR" \
    "${JAVA_FILES[@]}"

echo "==> Dexing with d8..."
mapfile -t CLASS_FILES < <(find "$CLASSES_DIR" -name "*.class" | sort)
d8 --min-api 26 --lib "$SDK_JAR" --output "$BUILD_DIR/dex" "${CLASS_FILES[@]}"

echo "==> Packaging aligned APK..."
python3 "$ROOT_DIR/scripts/package_apk.py" \
    "$BUILD_DIR/resources.ap_" \
    "$BUILD_DIR/dex/classes.dex" \
    "$BUILD_DIR/app-debug-unsigned.apk"

if [ ! -f "$KEYSTORE" ]; then
    echo "==> Generating debug keystore..."
    mkdir -p "$(dirname "$KEYSTORE")"
    keytool -genkeypair -v \
        -keystore "$KEYSTORE" \
        -storepass android \
        -alias androiddebugkey \
        -keypass android \
        -keyalg RSA \
        -keysize 2048 \
        -validity 10000 \
        -dname "CN=Android Debug,O=Android,C=US"
fi

OUT_APK="${APK_DIR}/remind-until-done-debug.apk"
echo "==> Signing debug APK..."
apksigner sign \
    --ks "$KEYSTORE" \
    --ks-pass pass:android \
    --key-pass pass:android \
    --ks-key-alias androiddebugkey \
    --out "$OUT_APK" \
    "$BUILD_DIR/app-debug-unsigned.apk"

echo "==> Verifying APK signature..."
apksigner verify --verbose "$OUT_APK"

echo "==> Build complete: $OUT_APK"
ls -lh "$OUT_APK"
