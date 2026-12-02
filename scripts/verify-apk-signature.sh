#!/usr/bin/env bash
# Verify a signed APK and optionally compare its certificate to a local details TXT.
set -euo pipefail

if [[ $# -lt 1 || $# -gt 2 ]]; then
  echo "Usage: bash scripts/verify-apk-signature.sh <signed.apk> [keystore-details.txt]" >&2
  exit 2
fi
APK="$1"
DETAILS="${2:-}"
command -v apksigner >/dev/null 2>&1 || { echo "Missing apksigner. Try: pkg install -y apksigner" >&2; exit 1; }
[[ -f "$APK" ]] || { echo "APK not found: $APK" >&2; exit 1; }

OUTPUT="$(apksigner verify --verbose --print-certs "$APK" 2>&1)" || {
  printf '%s\n' "$OUTPUT" >&2
  echo "APK signature verification failed." >&2
  exit 1
}
printf '%s\n' "$OUTPUT"
ACTUAL="$(printf '%s\n' "$OUTPUT" | awk -F': ' '/Signer #1 certificate SHA-256 digest:/ {print $2; exit}' | tr -d ':[:space:]' | tr '[:lower:]' '[:upper:]')"
[[ -n "$ACTUAL" ]] || { echo "Could not read the signer's SHA-256 fingerprint." >&2; exit 1; }

if [[ -n "$DETAILS" ]]; then
  [[ -f "$DETAILS" ]] || { echo "Details file not found: $DETAILS" >&2; exit 1; }
  EXPECTED="$(sed -n 's/^sha256_fingerprint:[[:space:]]*//p' "$DETAILS" | head -n 1 | tr -d ':[:space:]' | tr '[:lower:]' '[:upper:]')"
  [[ -n "$EXPECTED" ]] || { echo "No sha256_fingerprint entry in details file." >&2; exit 1; }
  if [[ "$ACTUAL" != "$EXPECTED" ]]; then
    echo "FAIL: APK certificate does not match the expected fingerprint." >&2
    exit 1
  fi
  echo "PASS: APK certificate matches the fingerprint in the details file."
else
  echo "PASS: APK signature is valid. No expected certificate was supplied for comparison."
fi
