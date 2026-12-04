# ◯ 0.0.7

Android ARM64 Bedrock Dedicated Server manager.

- App label: ◯
- Package: dev.servers.app (kept stable for update compatibility)
- Version: 0.0.7 (versionCode 6)
- Minimum Android: API 26; architecture: ARM64
- Build output: unsigned APK, signed locally with the existing private PKCS12 key.
- Runtime: Ubuntu ARM64, Box64, Android PRoot and its loader. Java server support and OpenJDK guest runtime are removed.

The app imports existing Bedrock Dedicated Server folders or ZIP archives. The in-app server-creation wizard and configuration-only server creation have been removed. The selected server's properties and worlds must already exist in its imported folder.

The Files tab supports private app storage and folders explicitly granted through Android's Storage Access Framework. An optional direct-server-folder mode registers an existing folder in primary shared storage without copying its worlds or configuration. Android 11 or later and the optional “Manage all files” access are required. The server executable is cached privately because shared storage may not permit direct execution; the original server folder and world data remain in place. Direct mode currently requires a Bedrock executable named `bedrock_server`; use copy mode for custom `start.sh`-only folders, SD cards and other storage providers.

The app follows the Android system language by default and lets the user override it manually. The interface supports English, Persian, Arabic, Simplified Chinese, Spanish, French, German, Russian, Portuguese, Hindi, Indonesian, Italian, Japanese, Korean, Turkish, Dutch and Urdu. Unlisted system languages fall back to English.

The file manager now treats renaming an item to its current name as a no-op, blocks name collisions, prevents renaming a running server folder and reports filesystem/provider failures rather than letting them crash the screen.

Each server has its own independent process and console. The console provides live combined stdout/stderr output, line-based command input, scrollback, text selection, copy and a Clear action that truncates only that server's saved console log. It is a Bedrock console, not a full interactive PTY terminal emulator like Termux; terminal behavior therefore cannot be claimed to be exactly identical to Termux.

The Bedrock ARM64 runtime and Box64 are bundled inside the APK, extracted once to private app storage and SHA-256 verified. First use can install the bundled runtime offline. A successful CI build still does not replace a real device test with the user's Bedrock server files.

The staged diagnostics workflow runs project preflight, downloads, Android SDK/NDK, native PRoot, Box64 and runtime checks, assembles an unsigned APK and validates the package metadata. The production build runs after diagnostics succeed. Only after the new APK artifact is successfully uploaded, the production workflow deletes all older GitHub Actions runs and their attached artifacts/logs; the current successful build and its APK artifact are retained.

## Local signing

Keep `app-keystore.p12` and its passwords outside the GitHub repository. To update an existing installation, use the same private key:

    pkg install -y apksigner openjdk-21
    bash scripts/sign-apk-termux.sh ~/storage/downloads/CIRCLE-APP-OUTPUT/circle-0.0.7-unsigned.apk ~/.private/sr-editor/app-keystore.p12 ~/.private/sr-editor/keystore-details.txt

    bash scripts/verify-apk-signature.sh ~/storage/downloads/CIRCLE-APP-OUTPUT/signed/circle-0.0.7-unsigned-signed.apk ~/.private/sr-editor/keystore-details.txt

Install only after Android `apksigner verify` succeeds and the certificate SHA-256 fingerprint matches your private key details. Never upload the private keystore or passwords to GitHub.
