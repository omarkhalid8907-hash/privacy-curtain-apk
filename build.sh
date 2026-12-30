#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="/home/antigravity/PrivacyCurtain"
SDK_DIR="/opt/android-sdk"
BUILD_TOOLS="$SDK_DIR/build-tools/35.0.0"
PLATFORM_JAR="$SDK_DIR/platforms/android-35/android.jar"

BUILD_DIR="$PROJECT_DIR/build"
GEN_DIR="$BUILD_DIR/gen"
CLASSES_DIR="$BUILD_DIR/classes"
DEX_DIR="$BUILD_DIR/dex"
KEYSTORE="$PROJECT_DIR/privacy_curtain.keystore"
KEY_ALIAS="privacycurtain"
KEY_PASS="PrivacyCurtain2026"
OUT_APK="/home/antigravity/PrivacyCurtain-v1.0.apk"

rm -rf "$BUILD_DIR"
mkdir -p "$GEN_DIR" "$CLASSES_DIR" "$DEX_DIR"

echo "[1/6] Compiling resources with aapt2..."
"$BUILD_TOOLS/aapt2" compile --dir "$PROJECT_DIR/res" -o "$BUILD_DIR/res.zip"

echo "[2/6] Linking resources and manifest..."
"$BUILD_TOOLS/aapt2" link \
  --proto-format \
  -o "$BUILD_DIR/temp.apk" \
  -I "$PLATFORM_JAR" \
  --manifest "$PROJECT_DIR/AndroidManifest.xml" \
  --java "$GEN_DIR" \
  --auto-add-overlay \
  "$BUILD_DIR/res.zip"

# Also link binary-format APK for direct installation
"$BUILD_TOOLS/aapt2" link \
  -o "$BUILD_DIR/unsigned.apk" \
  -I "$PLATFORM_JAR" \
  --manifest "$PROJECT_DIR/AndroidManifest.xml" \
  --auto-add-overlay \
  "$BUILD_DIR/res.zip"

rm -f "$BUILD_DIR/temp.apk"

echo "[3/6] Compiling Java sources..."
javac --release 11 \
  -encoding UTF-8 \
  -classpath "$PLATFORM_JAR" \
  -d "$CLASSES_DIR" \
  $(find "$PROJECT_DIR/src" "$GEN_DIR" -name '*.java')

echo "[4/6] Dexing bytecode with d8..."
"$BUILD_TOOLS/d8" \
  --min-api 26 \
  --lib "$PLATFORM_JAR" \
  --output "$DEX_DIR" \
  $(find "$CLASSES_DIR" -name '*.class')

echo "[5/6] Packaging and aligning APK..."
cp "$DEX_DIR/classes.dex" "$BUILD_DIR/classes.dex"
python3 - <<PY
import zipfile
with zipfile.ZipFile("$BUILD_DIR/unsigned.apk", "a", compression=zipfile.ZIP_DEFLATED) as zf:
    zf.write("$BUILD_DIR/classes.dex", "classes.dex")
PY

"$BUILD_TOOLS/zipalign" -f -p 4 "$BUILD_DIR/unsigned.apk" "$BUILD_DIR/aligned.apk"

echo "[6/6] Signing APK..."
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair \
    -v \
    -keystore "$KEYSTORE" \
    -storepass "$KEY_PASS" \
    -keypass "$KEY_PASS" \
    -alias "$KEY_ALIAS" \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -dname "CN=Privacy Curtain, OU=Personal, O=PrivacyCurtain, L=Cairo, S=Cairo, C=EG"
fi

"$BUILD_TOOLS/apksigner" sign \
  --ks "$KEYSTORE" \
  --ks-pass "pass:$KEY_PASS" \
  --ks-key-alias "$KEY_ALIAS" \
  --key-pass "pass:$KEY_PASS" \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --out "$OUT_APK" \
  "$BUILD_DIR/aligned.apk"

echo "=== VERIFYING SIGNATURE ==="
"$BUILD_TOOLS/apksigner" verify --verbose --print-certs "$OUT_APK"

echo "=== DUMPING BADGING ==="
"$BUILD_TOOLS/aapt2" dump badging "$OUT_APK" | head -n 40

echo "=== APK SIZE ==="
ls -lh "$OUT_APK"
