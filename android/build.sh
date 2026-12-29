#!/bin/bash
# Manual APK build (no Gradle): aapt2 -> javac -> d8 -> zipalign -> apksigner
#
# Variants:
#   VARIANT=fa-en  Persian+English models (default)
#   VARIANT=fa     Persian-only (en.tzf.gz excluded, ~32MB smaller)
# Signing:
#   SIGN=debug     debug keystore (default)
#   SIGN=release   ../release/floatingmic-release.keystore, alias floatingmic,
#                  password read from ../release/keystore-password.txt
#                  (passed to apksigner via env, never printed)
# Output: OUT_APK, default ../FloatingMic-<version>-<variant>.apk
set -euo pipefail
cd "$(dirname "$0")"

export JAVA_HOME="${JAVA_HOME:-$PWD/../.tools/jdk}"
export ANDROID_HOME="${ANDROID_HOME:-$PWD/../.tools/sdk}"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$ANDROID_HOME/build-tools/34.0.0"
AJAR="$ANDROID_HOME/platforms/android-34/android.jar"
VARIANT="${VARIANT:-fa-en}"
SIGN="${SIGN:-debug}"
VERSION_CODE="${VERSION_CODE:-12}"
VERSION_NAME="${VERSION_NAME:-3.2}"
OUT_APK="${OUT_APK:-$PWD/../FloatingMic-${VERSION_NAME}-${VARIANT}.apk}"

case "$VARIANT" in
  fa|fa-en) ;;
  *) echo "VARIANT must be fa or fa-en" >&2; exit 1 ;;
esac

rm -rf build
mkdir -p build/gen build/classes build/dex build/assets

echo "== stage assets (variant: $VARIANT) =="
for f in assets/*; do
  base="$(basename "$f")"
  if [ "$VARIANT" = "fa" ] && [ "$base" = "en.tzf.gz" ]; then
    echo "   exclude $base (Persian-only)"
    continue
  fi
  cp "$f" "build/assets/$base"
done
ls -lh build/assets

echo "== aapt2 compile =="
"$BT/aapt2" compile --dir res -o build/res.zip

echo "== aapt2 link =="
"$BT/aapt2" link -o build/unsigned.apk \
  -I "$AJAR" \
  --manifest AndroidManifest.xml \
  -A build/assets \
  --java build/gen \
  --min-sdk-version 26 --target-sdk-version 34 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  -0 tzf -0 onnx -0 wasm -0 gz \
  build/res.zip

echo "== javac =="
find src build/gen -name '*.java' > build/sources.txt
javac -encoding UTF-8 -source 8 -target 8 -cp "$AJAR" -d build/classes @build/sources.txt

echo "== d8 =="
find build/classes -name '*.class' > build/classes.txt
JAVA_OPTS=-Xmx512m "$BT/d8" --lib "$AJAR" --min-api 26 --output build/dex @build/classes.txt

echo "== pack dex =="
(cd build/dex && zip -q ../unsigned.apk classes.dex)

echo "== zipalign =="
"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk

echo "== apksigner sign ($SIGN) =="
if [ "$SIGN" = "release" ]; then
  SIGNING_DIR="${FM_SIGNING_DIR:-../release}"
  if [ -z "${FM_SIGNING_DIR:-}" ] && [ -n "${LOCALAPPDATA:-}" ] && command -v cygpath >/dev/null; then
    LOCAL_KEYS="$(cygpath -u "$LOCALAPPDATA")/FloatingMic/Signing"
    if [ -f "$LOCAL_KEYS/floatingmic-release.keystore" ]; then SIGNING_DIR="$LOCAL_KEYS"; fi
  fi
  KS_PASS="$(tr -d '\r\n' < "$SIGNING_DIR/keystore-password.txt")"
  export KS_PASS
  "$BT/apksigner" sign --ks "$SIGNING_DIR/floatingmic-release.keystore" \
    --ks-key-alias floatingmic \
    --ks-pass env:KS_PASS --key-pass env:KS_PASS \
    --out "$OUT_APK" build/aligned.apk
  unset KS_PASS
else
  if [ ! -f debug.keystore ]; then
    keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
      -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
      -dname "CN=Android Debug,O=Android,C=US"
  fi
  "$BT/apksigner" sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android \
    --out "$OUT_APK" build/aligned.apk
fi

echo "== verify =="
"$BT/apksigner" verify --verbose "$OUT_APK" | head -5
"$BT/aapt2" dump badging "$OUT_APK" | head -5
echo "assets in APK:"
unzip -l "$OUT_APK" | grep -E "assets/" || true
ls -lh "$OUT_APK"
echo "OK: $OUT_APK"
