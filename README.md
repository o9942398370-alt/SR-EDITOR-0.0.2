# ◯ 0.0.4

Android ARM64 Bedrock Dedicated Server manager.

- App label: ◯
- Package: dev.servers.app (kept stable for update compatibility)
- Version: 0.0.4 (versionCode 3)
- Minimum Android: API 26; architecture: ARM64
- Build output: unsigned APK, signed locally with the existing private PKCS12 key.
- Runtime: Ubuntu ARM64, Box64, Android PRoot and its loader. Java server support and OpenJDK guest runtime are removed.

The app manages Bedrock server folders, server properties, worlds, packs, logs and independent server consoles. New server configurations are created in the app-private home/servers folder. A configuration-only server still needs the actual Linux Bedrock Dedicated Server files (including bedrock_server) before it can start; the app does not download a server binary.

First use works offline. The Bedrock runtime is included inside the APK, extracted once to private app storage and SHA-256 verified. No runtime is downloaded from GitHub or another public server.

The Files tab manages the app's private storage and folders that the user grants through Android's Storage Access Framework. Android does not allow this app to browse other apps' private /data/data folders without root; Android may also restrict some shared folders.

GitHub Actions runs the staged runtime diagnostics first. The production APK build starts automatically after those diagnostics pass. A successful build does not replace a real device test of a Bedrock server executable.

## Local signing

Keep app-keystore.p12 and its passwords outside the GitHub repository. To update the installed 0.0.3 release, use the same private key:

    pkg install -y apksigner openjdk-21
    bash scripts/sign-apk-termux.sh ~/storage/downloads/CIRCLE-APP-OUTPUT/circle-0.0.4-unsigned.apk ~/.private/sr-editor/app-keystore.p12 ~/.private/sr-editor/keystore-details.txt

    bash scripts/verify-apk-signature.sh ~/storage/downloads/CIRCLE-APP-OUTPUT/signed/circle-0.0.4-unsigned-signed.apk ~/.private/sr-editor/keystore-details.txt

Install only after Android apksigner verify succeeds and the certificate SHA-256 fingerprint matches your private key details. Never upload the private keystore or passwords to GitHub.
