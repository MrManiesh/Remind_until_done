#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")" && pwd)"
SDK_JAR="${HOME}/.android-sdk/platforms/android-34/android.jar"
BUILD_DIR="${ROOT_DIR}/build"
GEN_DIR="${BUILD_DIR}/gen"
RES_ZIP_DIR="${BUILD_DIR}/res_compiled"
CLASSES_DIR="${BUILD_DIR}/classes"
TEST_CLASSES_DIR="${BUILD_DIR}/test_classes"
APK_DEBUG_DIR="${BUILD_DIR}/outputs/apk/debug"
APK_RELEASE_DIR="${BUILD_DIR}/outputs/apk/release"
KEYSTORE="${HOME}/.android/debug.keystore"
REL_ENV="${HOME}/.android/remind-until-done-release.env"

VERSION_CODE=5
VERSION_NAME="1.4.0"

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
rm -rf "$BUILD_DIR/gen" "$BUILD_DIR/res_compiled" "$BUILD_DIR/classes" "$BUILD_DIR/dex" "$APK_DEBUG_DIR" "$APK_RELEASE_DIR"
mkdir -p "$GEN_DIR" "$RES_ZIP_DIR" "$CLASSES_DIR" "$BUILD_DIR/dex" "$APK_DEBUG_DIR" "$APK_RELEASE_DIR"

echo "==> Preparing manifest for aapt2..."
python3 - <<PYEOF
with open("${ROOT_DIR}/app/src/main/AndroidManifest.xml", "r", encoding="utf-8") as f:
    txt = f.read()
if 'package=' not in txt:
    txt = txt.replace('<manifest ', '<manifest package="com.reminduntildone" ', 1)
with open("${BUILD_DIR}/AndroidManifest.xml", "w", encoding="utf-8") as f:
    f.write(txt)
PYEOF

echo "==> Compiling resources with aapt2..."
aapt2 compile --dir "$ROOT_DIR/app/src/main/res" -o "$RES_ZIP_DIR/res.zip"

echo "==> Linking resources & generating R.java..."
aapt2 link \
    -o "$BUILD_DIR/resources.ap_" \
    -I "$SDK_JAR" \
    --manifest "$BUILD_DIR/AndroidManifest.xml" \
    --java "$GEN_DIR" \
    --min-sdk-version 26 \
    --target-sdk-version 34 \
    --version-code "$VERSION_CODE" \
    --version-name "$VERSION_NAME" \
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
    "$BUILD_DIR/app-unsigned.apk"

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

OUT_DEBUG_APK="${APK_DEBUG_DIR}/remind-until-done-debug.apk"
echo "==> Signing debug APK..."
apksigner sign \
    --ks "$KEYSTORE" \
    --ks-pass pass:android \
    --key-pass pass:android \
    --ks-key-alias androiddebugkey \
    --out "$OUT_DEBUG_APK" \
    "$BUILD_DIR/app-unsigned.apk"

echo "==> Verifying debug APK signature..."
apksigner verify --verbose "$OUT_DEBUG_APK"

if [ -f "$REL_ENV" ]; then
    # shellcheck disable=SC1090
    source "$REL_ENV"
fi

if [ -n "${RELEASE_KEYSTORE:-}" ] && [ -f "${RELEASE_KEYSTORE}" ]; then
    OUT_RELEASE_APK="${APK_RELEASE_DIR}/remind-until-done-v${VERSION_NAME}-release.apk"
    echo "==> Signing release APK..."
    apksigner sign \
        --ks "$RELEASE_KEYSTORE" \
        --ks-pass "pass:${RELEASE_STORE_PASS}" \
        --key-pass "pass:${RELEASE_KEY_PASS}" \
        --ks-key-alias "${RELEASE_KEY_ALIAS:-reminduntildone}" \
        --out "$OUT_RELEASE_APK" \
        "$BUILD_DIR/app-unsigned.apk"

    echo "==> Verifying release APK signature..."
    apksigner verify --verbose --print-certs "$OUT_RELEASE_APK"
    ls -lh "$OUT_RELEASE_APK"
fi

ls -lh "$OUT_DEBUG_APK"
