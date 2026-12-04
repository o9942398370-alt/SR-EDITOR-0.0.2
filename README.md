# ◯ 0.0.6

Android ARM64 Bedrock Dedicated Server manager.

- App label: ◯
- Package: dev.servers.app (kept stable for update compatibility)
- Version: 0.0.6 (versionCode 5)
- Minimum Android: API 26; architecture: ARM64
- Build output: unsigned APK, signed locally with the existing private PKCS12 key.
- Runtime: Ubuntu ARM64, Box64, Android PRoot and its loader. Java server support and OpenJDK guest runtime are removed.

The app manages Bedrock server folders, server properties, worlds, packs, logs and independent server consoles. New server configurations are created in the app-private home/servers folder. A configuration-only server can receive a complete Linux Bedrock server folder through its Attach server files action; server.properties is preserved and conflicting files are not overwritten. The app does not download a server binary.

The app automatically follows the Android device language. The interface includes English, Persian, Arabic, Simplified Chinese, Spanish, French, German, Russian, Portuguese, Hindi, Indonesian, Italian, Japanese, Korean, Turkish, Dutch and Urdu. Unlisted system languages fall back to English. Some detailed diagnostic and help text remains in English.

The server console now provides a scrollable 1,000-line view, text selection, copy-all, live output, and direct stdin command submission. Output is displayed without synthetic timestamps. It is a Bedrock server console, not a full interactive PTY terminal emulator like Termux.

First use works offline. The Bedrock runtime is included inside the APK, extracted once to private app storage and SHA-256 verified. No runtime is downloaded from GitHub or another public server.

The Files tab manages the app's private storage and folders that the user grants through Android's Storage Access Framework. Android does not allow this app to browse other apps' private /data/data folders without root; Android may also restrict some shared folders.

GitHub Actions runs the staged runtime diagnostics first. The production APK build starts automatically after those diagnostics pass. A successful build does not replace a real device test of a Bedrock server executable.

## Local signing

Keep app-keystore.p12 and its passwords outside the GitHub repository. To update the installed 0.0.3 release, use the same private key:

    pkg install -y apksigner openjdk-21
    bash scripts/sign-apk-termux.sh ~/storage/downloads/CIRCLE-APP-OUTPUT/circle-0.0.6-unsigned.apk ~/.private/sr-editor/app-keystore.p12 ~/.private/sr-editor/keystore-details.txt

    bash scripts/verify-apk-signature.sh ~/storage/downloads/CIRCLE-APP-OUTPUT/signed/circle-0.0.6-unsigned-signed.apk ~/.private/sr-editor/keystore-details.txt

Install only after Android apksigner verify succeeds and the certificate SHA-256 fingerprint matches your private key details. Never upload the private keystore or passwords to GitHub.
