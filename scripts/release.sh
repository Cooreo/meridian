#!/usr/bin/env bash
# One-command release: build, sign with the permanent release key, verify, name, place.
# Refuses to place an APK unless every check passes. Never publish a debug key.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
KEYSTORE="${MERIDIAN_KEYSTORE:-$ROOT/app/keys/meridian-release.jks}"
ALIAS="${MERIDIAN_KEY_ALIAS:-meridian-release}"
STOREPASS="${MERIDIAN_STOREPASS:?Set MERIDIAN_STOREPASS}"
KEYPASS="${MERIDIAN_KEYPASS:?Set MERIDIAN_KEYPASS}"
VERSION_CODE="${1:?Usage: scripts/release.sh <versionCode> <versionName>}"
VERSION_NAME="${2:?Usage: scripts/release.sh <versionCode> <versionName>}"

[[ "$VERSION_CODE" =~ ^[0-9]+$ ]] || { echo "versionCode must be numeric"; exit 1; }
[[ "$VERSION_NAME" =~ ^[0-9]+\.[0-9]+(\.[0-9]+)?$ ]] || { echo "versionName must be numeric dotted"; exit 1; }
[[ -f "$KEYSTORE" ]] || { echo "Release keystore missing: $KEYSTORE"; exit 1; }
[[ "$KEYSTORE" != *debug* ]] || { echo "Refusing to sign with a debug keystore"; exit 1; }

JAVA="${JAVA_BIN:-/tmp/toolchain/jdk_extract/jdk4py/java-runtime/bin/java}"
AAPT2="${AAPT2:-/tmp/toolchain/sdk/build-tools/34.0.0/aapt2}"
APKSIGNER_JAR="${APKSIGNER_JAR:-/tmp/toolchain/minapk/package/tools/apksigner.jar}"
OUT="$ROOT/app/release/meridian-v${VERSION_CODE}.apk"
STAGE="$ROOT/app/build/meridian-v${VERSION_CODE}.apk"

python3 "$ROOT/scripts/build_apk.py" --project "$ROOT/app" --out "$STAGE" \
  --keystore "$KEYSTORE" --alias "$ALIAS" --storepass "$STOREPASS" --keypass "$KEYPASS" \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME"

# Verification gate
[[ $(stat -c%s "$STAGE") -lt 100000000 ]] || { echo "APK exceeds 100 MB GitHub limit"; exit 1; }
BADGING="$($AAPT2 dump badging "$STAGE")"
echo "$BADGING" | grep -q "name='app.meridian.calendar'" || { echo "Wrong applicationId"; exit 1; }
echo "$BADGING" | grep -q "versionCode='${VERSION_CODE}'" || { echo "versionCode mismatch"; exit 1; }
"$JAVA" -jar "$APKSIGNER_JAR" verify --verbose "$STAGE" | grep -q "Verified using v2 scheme (APK Signature Scheme v2): true" \
  || { echo "v2 signature verification failed"; exit 1; }
SHA_RELEASE="$("$JAVA" -jar "$APKSIGNER_JAR" verify --print-certs "$STAGE" | grep 'SHA-256 digest' | awk '{print $NF}')"
[[ -n "$SHA_RELEASE" ]] || { echo "Could not read signing certificate"; exit 1; }
if [[ -f "$ROOT/app/release/meridian-v1.apk" ]]; then
  SHA_V1="$("$JAVA" -jar "$APKSIGNER_JAR" verify --print-certs "$ROOT/app/release/meridian-v1.apk" | grep 'SHA-256 digest' | awk '{print $NF}')"
  [[ "$SHA_V1" == "$SHA_RELEASE" ]] || { echo "Certificate differs from v1 release; would cause a package conflict"; exit 1; }
fi
mv "$STAGE" "$OUT"
SHA256_APK="$(sha256sum "$OUT" | awk '{print $1}')"
SIZE_APK="$(stat -c%s "$OUT")"
cat > "$ROOT/app/release/latest.json" <<JSON
{
  "versionCode": ${VERSION_CODE},
  "versionName": "${VERSION_NAME}",
  "fileName": "meridian-v${VERSION_CODE}.apk",
  "sizeBytes": ${SIZE_APK},
  "sha256": "${SHA256_APK}",
  "signingCertSha256": "${SHA_RELEASE}",
  "packageName": "app.meridian.calendar"
}
JSON
echo "RELEASE READY: $OUT ($(stat -c%s "$OUT") bytes, versionCode $VERSION_CODE, cert $SHA_RELEASE)"
