#!/usr/bin/env bash
# Align and sign an unsigned SR-EDITOR release APK locally on Android/Termux.
# The PKCS12 keystore and its passwords are never copied into this project.
set -euo pipefail

usage() {
  cat <<'USAGE'
Usage:
  bash scripts/sign-apk-termux.sh <unsigned.apk> <private-keystore.p12> [key-alias-or-keystore-details.txt]

The optional third argument may be either the key alias or the local details TXT.
If it is omitted, the script looks for keystore-details.txt beside the keystore,
then prompts for the alias. Passwords are always requested interactively (hidden).
USAGE
}

if [[ $# -lt 2 || $# -gt 3 ]]; then usage; exit 2; fi

APK_IN="$1"
KEYSTORE="$2"
ALIAS_ARG="${3:-}"

for tool in apksigner java; do
  command -v "$tool" >/dev/null 2>&1 || {
    echo "Missing tool: $tool" >&2
    echo "In Termux try: pkg install -y apksigner openjdk-21" >&2
    exit 1
  }
done
[[ -f "$APK_IN" ]] || { echo "APK not found: $APK_IN" >&2; exit 1; }
[[ -f "$KEYSTORE" ]] || { echo "Keystore not found: $KEYSTORE" >&2; exit 1; }

DETAILS=""
ALIAS=""
if [[ -n "$ALIAS_ARG" && -f "$ALIAS_ARG" ]]; then
  DETAILS="$ALIAS_ARG"
  ALIAS="$(sed -n 's/^key_alias:[[:space:]]*//p' "$DETAILS" | head -n 1 | tr -d '\r')"
elif [[ -n "$ALIAS_ARG" ]]; then
  ALIAS="$ALIAS_ARG"
  if [[ -f "$(dirname "$KEYSTORE")/keystore-details.txt" ]]; then
    DETAILS="$(dirname "$KEYSTORE")/keystore-details.txt"
  fi
else
  if [[ -f "$(dirname "$KEYSTORE")/keystore-details.txt" ]]; then
    DETAILS="$(dirname "$KEYSTORE")/keystore-details.txt"
    ALIAS="$(sed -n 's/^key_alias:[[:space:]]*//p' "$DETAILS" | head -n 1 | tr -d '\r')"
  fi
fi

if [[ -z "$ALIAS" ]]; then
  read -r -p "Keystore alias: " ALIAS
fi
[[ -n "$ALIAS" ]] || { echo "Alias cannot be empty" >&2; exit 1; }

# A release input from this project must be unsigned. Refuse accidental
# re-signing of a debug-signed or previously signed APK.
if apksigner verify "$APK_IN" >/dev/null 2>&1; then
  echo "This APK is already signed. Use the *-unsigned.apk release asset." >&2
  exit 1
fi

OUT_DIR="$(dirname "$APK_IN")/signed"
mkdir -p "$OUT_DIR"
BASE="$(basename "$APK_IN" .apk)"
ALIGNED=""
SIGNED="$OUT_DIR/${BASE}-signed.apk"

cleanup_passwords() {
  unset SR_STORE_PASS SR_KEY_PASS 2>/dev/null || true
}
trap cleanup_passwords EXIT

read -r -s -p "Keystore password: " STORE_PASS; printf '\n'
read -r -s -p "Key password: " KEY_PASS; printf '\n'
export SR_STORE_PASS="$STORE_PASS" SR_KEY_PASS="$KEY_PASS"
unset STORE_PASS KEY_PASS

 # AGP-generated release APKs are already aligned. Avoid requiring a separate
 # zipalign package in Termux and do not modify the APK before signing.
 ALIGNED="$APK_IN"
apksigner sign \
  --ks "$KEYSTORE" \
  --ks-type PKCS12 \
  --ks-key-alias "$ALIAS" \
  --ks-pass env:SR_STORE_PASS \
  --key-pass env:SR_KEY_PASS \
  --out "$SIGNED" \
  "$ALIGNED"

VERIFY_OUTPUT="$(apksigner verify --verbose --print-certs "$SIGNED" 2>&1)" || {
  printf '%s\n' "$VERIFY_OUTPUT" >&2
  echo "Signature verification failed." >&2
  exit 1
}
printf '%s\n' "$VERIFY_OUTPUT"
ACTUAL_FP="$(printf '%s\n' "$VERIFY_OUTPUT" | awk -F': ' '/Signer #1 certificate SHA-256 digest:/ {print $2; exit}' | tr -d ':[:space:]' | tr '[:lower:]' '[:upper:]')"
[[ -n "$ACTUAL_FP" ]] || { echo "Could not read the signer's SHA-256 certificate fingerprint." >&2; exit 1; }

if [[ -n "$DETAILS" && -f "$DETAILS" ]]; then
  EXPECTED_FP="$(sed -n 's/^sha256_fingerprint:[[:space:]]*//p' "$DETAILS" | head -n 1 | tr -d ':[:space:]' | tr '[:lower:]' '[:upper:]')"
  if [[ -n "$EXPECTED_FP" && "$ACTUAL_FP" != "$EXPECTED_FP" ]]; then
    echo "Certificate fingerprint does not match keystore-details.txt." >&2
    echo "Do not install this APK as an update to the app signed by the expected key." >&2
    exit 1
  fi
  if [[ -n "$EXPECTED_FP" ]]; then
    echo "Certificate fingerprint matches keystore-details.txt."
  fi
fi

# Input APK is signed in place only through the separate output path; no temp alignment file.
cleanup_passwords
trap - EXIT
echo
echo "Signed APK: $SIGNED"
echo "The keystore was used locally and was not copied into the project."
