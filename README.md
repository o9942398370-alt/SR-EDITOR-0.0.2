# SR-EDITOR 0.0.2

Android ARM64 Minecraft server manager source and GitHub Actions build workflow.

- Package: `dev.servers.app`
- Version: `0.0.2` (versionCode 1)
- Minimum Android: API 26
- Build output: unsigned APK; sign locally with a private PKCS12 keystore.
- Runtime release assets: Ubuntu ARM64 rootfs with OpenJDK 21 and Box64, plus an Android ARM64 PRoot executable and loader bundled in the APK.
- Runtime download: the APK is configured by CI to download the matching runtime from the latest public release of its own GitHub repository.

The Servers screen keeps a separate process, log, and command input for every imported server. Status chips and Start/Stop controls refresh while the screen is open. Optional crash auto-restart is capped at five consecutive retries per server. The runtime is downloaded and checksum-verified on first launch; no Termux package or RUN_COMMAND permission is used by the app.

See [README_FA.md](README_FA.md) for Termux and GitHub instructions.

**Verification note:** the source has received static checks, but this project has not yet completed a GitHub Actions Android build or a physical-device server test. Treat the first CI run and device run as validation, not as already-proven success.


## Local APK signing (Termux)

GitHub Actions deliberately publishes an **unsigned release APK**. Sign it locally with a private PKCS12 keystore; do not commit the keystore or a password/details TXT to GitHub.

```bash
pkg install -y apksigner zipalign openjdk-21
mkdir -p ~/.private/sr-editor
chmod 700 ~/.private ~/.private/sr-editor
# Copy app-keystore.p12 and keystore-details.txt from Download into this private folder.
chmod 600 ~/.private/sr-editor/app-keystore.p12 ~/.private/sr-editor/keystore-details.txt

bash scripts/sign-apk-termux.sh \
  ~/storage/downloads/SR-EDITOR-OUTPUT/SR-EDITOR-0.0.2-unsigned.apk \
  ~/.private/sr-editor/app-keystore.p12 \
  ~/.private/sr-editor/keystore-details.txt

bash scripts/verify-apk-signature.sh \
  ~/storage/downloads/SR-EDITOR-OUTPUT/signed/SR-EDITOR-0.0.2-unsigned-signed.apk \
  ~/.private/sr-editor/keystore-details.txt
```

The signing script reads only the alias and expected SHA-256 certificate fingerprint from the optional details TXT; it prompts for both passwords with terminal echo disabled. It aligns the APK, signs it, verifies the signature, and compares the resulting certificate fingerprint with the TXT. The aligned intermediate file is deleted after a successful signing. Only install the signed APK after both commands report success.

**Security:** never put `.p12`, `.jks`, `keystore-details.txt`, `keystore.properties`, passwords, or GitHub tokens in the repository. A details TXT containing a plaintext password must be treated as sensitive. If a keystore/password has been shared outside your private device, consider it exposed; rotating to a new certificate breaks update compatibility with installations signed by the old certificate.
