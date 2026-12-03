# ◯ 0.0.3

Android ARM64 Minecraft server manager.

- App label: `◯`
- Package: `dev.servers.app` (kept stable for update compatibility)
- Version: `0.0.3` (versionCode 2)
- Minimum Android: API 26
- Architecture: ARM64
- Build output: unsigned APK; sign locally with the same private PKCS12 keystore used for the previous release.
- Runtime: Ubuntu ARM64, OpenJDK 21, Box64, Android PRoot and its loader are packaged with the APK.

The app imports server folders, server ZIP files and Bedrock packs from folders/files selected on the device. It keeps imported server files and logs in its private app storage. Each server has its own process, status, console log and command input.

**No public runtime download is used on the phone.** On the first server start, the app extracts the bundled Linux runtime into private storage and verifies its SHA-256 checksum. The app does not need Termux or a Termux intent. Android's Internet permission remains necessary for the Minecraft server itself to accept network connections.

The production APK is named `circle-0.0.3-unsigned.apk`. GitHub Actions also checks the APK archive and metadata. A physical-device test of actual Bedrock and Java server startup is still required; a successful APK build alone does not prove that every server binary will run.

## Local signing on Android / Termux

Keep the private keystore outside the GitHub repository. To preserve update compatibility, use the same PKCS12 key that signed the earlier 0.0.2 APK.

```bash
pkg install -y apksigner openjdk-21
bash scripts/sign-apk-termux.sh \
  ~/storage/downloads/SR-EDITOR-OUTPUT/circle-0.0.3-unsigned.apk \
  ~/.private/sr-editor/app-keystore.p12 \
  ~/.private/sr-editor/keystore-details.txt

bash scripts/verify-apk-signature.sh \
  ~/storage/downloads/SR-EDITOR-OUTPUT/signed/circle-0.0.3-unsigned-signed.apk \
  ~/.private/sr-editor/keystore-details.txt
```

Install only after Android `apksigner verify` succeeds and the certificate SHA-256 fingerprint matches the value in your private details file. Never upload the private keystore or its passwords to GitHub.
