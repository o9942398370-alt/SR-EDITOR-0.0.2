#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

APP_GRADLE="app/build.gradle"
RUNTIME_JAVA="app/src/main/java/dev/servers/app/RuntimeInstaller.java"
RUNTIME_SCRIPT="scripts/build-runtime-arm64.sh"
WORKFLOW=".github/workflows/build.yml"

for file in "$APP_GRADLE" "$RUNTIME_JAVA" "$RUNTIME_SCRIPT" "$WORKFLOW" \
  app/src/main/java/dev/servers/app/MainActivity.java \
  app/src/main/java/dev/servers/app/AppLocalizer.java \
  app/src/main/java/dev/servers/app/ServerRuntimeService.java \
  app/src/main/java/dev/servers/app/ServerRepository.java \
  app/src/main/java/dev/servers/app/PackInstaller.java \
  app/src/main/AndroidManifest.xml \
  vendor/box64-main.zip vendor/BOX64-LICENSE; do
  [[ -s "$file" ]] || { echo "Missing or empty required file: $file" >&2; exit 1; }
done

# All shell scripts must parse before an expensive native build starts.
while IFS= read -r -d '' script; do
  bash -n "$script"
done < <(find scripts -type f -name '*.sh' -print0)

python3 - <<'PY'
from pathlib import Path
import re
import xml.etree.ElementTree as ET
root = Path('.')
app = (root / 'app/build.gradle').read_text()
runtime_java = (root / 'app/src/main/java/dev/servers/app/RuntimeInstaller.java').read_text()
runtime_sh = (root / 'scripts/build-runtime-arm64.sh').read_text()
workflow = (root / '.github/workflows/build.yml').read_text()
readme = (root / 'README.md').read_text()
diagnostics_workflow = (root / '.github/workflows/diagnostics.yml').read_text()
main_activity = (root / 'app/src/main/java/dev/servers/app/MainActivity.java').read_text()
strings = (root / 'app/src/main/res/values/strings.xml').read_text()

assert re.search(r"versionName\s+'0\.0\.7'", app), 'Gradle versionName must be 0.0.7'
assert re.search(r'versionCode\s+6\b', app), 'Gradle versionCode must be 6'
assert 'runtime-arm64-v0.0.4.tar.xz' not in app
assert 'runtime-arm64.tar.xz' in runtime_java
assert 'copyAsset(context, ARCHIVE_ASSET' in runtime_java
assert 'RUNTIME_ASSET_URL' not in runtime_java and 'HttpURLConnection' not in runtime_java
repository_java = (root / 'app/src/main/java/dev/servers/app/ServerRepository.java').read_text()
runtime_service = (root / 'app/src/main/java/dev/servers/app/ServerRuntimeService.java').read_text()
localizer_java = (root / 'app/src/main/java/dev/servers/app/AppLocalizer.java').read_text()
assert 'PICK_SERVER_ATTACH' in main_activity and 'attachServerFiles' in repository_java, 'Configuration-only servers must support attaching complete BDS files'
assert 'boolean launchReady = launchRoot != null' in main_activity, 'Periodic UI refresh must not re-enable Start for a configuration-only server'
assert 'setTextIsSelectable(true)' in main_activity and 'terminalScroll' in main_activity and 'Copy output' in main_activity, 'Console must support scrollback and copying'
assert 'getDeviceLanguage()' in main_activity and 'isRightToLeftLanguage()' in main_activity, 'App must follow device locale and handle RTL languages'
assert all(code in localizer_java for code in ['"ar"', '"zh"', '"es"', '"fr"', '"de"', '"ru"', '"pt"', '"hi"', '"id"', '"it"', '"ja"', '"ko"', '"tr"', '"nl"', '"ur"']), 'All 15 additional language codes must exist'
assert 'public static String getLaunchIssue(File serverRoot)' in repository_java, 'Server import must validate start.sh dependencies'
assert 'world/packs overlay, not a complete Bedrock server' in repository_java, 'Overlay ZIPs must be rejected with a clear explanation'
assert 'ServerRepository.getLaunchIssue(serverRoot)' in runtime_service, 'Server start must re-check required launch files'
assert 'appendLog(folder, \"> \" + submitted)' in runtime_service, 'Submitted console commands must be echoed even if the server is stopped'
assert 'runtime-arm64-v0.0.4.tar.xz' in runtime_sh
assert 'runtime-arm64-v0.0.4.tar.xz' in workflow
assert 'circle-0.0.7-unsigned.apk' in workflow
assert 'versionCode 6' in readme
assert 'DROIDNATIVE_COMMIT:' in workflow
assert re.search(r'DROIDNATIVE_COMMIT:\s*([0-9a-f]+)', workflow).group(1) == re.search(r'DROIDNATIVE_COMMIT:\s*([0-9a-f]+)', diagnostics_workflow).group(1)
assert 'isRegularFileInRootfs' in runtime_java and 'resolveRootfsPath' in runtime_java, 'Runtime path checks must resolve guest paths inside rootfs'
repository_java = (root / 'app/src/main/java/dev/servers/app/ServerRepository.java').read_text()
runtime_service = (root / 'app/src/main/java/dev/servers/app/ServerRuntimeService.java').read_text()
assert 'createServer(String displayName' not in repository_java, 'Server creation must be removed from the app'
assert 'nextAvailablePortPair()' not in repository_java, 'Server creation and automatic port selection must be removed'
assert 'autoRestartPreferenceKey' in repository_java and 'autoRestartPreferenceKey' in runtime_service, 'Auto-restart must be per-server'
assert 'Auto-restart attempt ' in runtime_service and 'five consecutive' not in runtime_service, 'Auto-restart must not stop after five attempts'
assert '.jar' not in repository_java and '.jar' not in runtime_service, 'Java server support must be removed'
assert 'renderFiles()' in main_activity and 'PICK_PHONE_STORAGE' in main_activity, 'Phone/private file manager must exist'
assert 'showProfessionalServerDialog()' not in main_activity and 'showAutomaticServerDialog()' not in main_activity, 'Server creation UI must be removed'
assert 'showCreateServerChoice' not in main_activity and 'addButton("Create server"' not in main_activity
assert 'preferences.getString("language", "")' in main_activity and 'showLanguagePicker()' in main_activity, 'Manual language selection must be available'
assert 'direct_server_folders' in main_activity and 'registerDirectServerFolder' in repository_java, 'Direct server-folder mode must register originals'
assert 'prepareDirectLaunch' in runtime_service and 'direct-server-bin' in runtime_service, 'Direct mode must privately cache its executable'
assert 'MANAGE_EXTERNAL_STORAGE' in (root / 'app/src/main/AndroidManifest.xml').read_text(), 'Direct mode storage permission must be declared'
assert '0xffc62828' in main_activity and 'applyToggleStatusBorder' in main_activity, 'Toggle borders must show red/green states'
assert 'ServerRuntimeService.clearConsoleLog(this, server)' in main_activity and 'clearConsoleLog(Context context' in runtime_service, 'Console Clear must truncate only the selected log'
assert 'Files.move(item.toPath(), target.toPath())' in main_activity, 'Private file rename must use guarded NIO move'
assert 'OpenJDK 21' not in runtime_sh and '/usr/bin/java' not in runtime_sh, 'Linux runtime must not bundle Java'
assert 'cleanup_proc_mount' in runtime_sh and 'util-linux' in runtime_sh, 'Runtime build must reliably unmount proc'
assert 'refusing to archive' in runtime_sh, 'Runtime archive must reject an active proc mount'
assert 'BOX64_BUNDLE_DIR' in runtime_sh and 'sha256sum --check' in runtime_sh, 'Runtime must install and verify the host-downloaded Box64 bundle'
assert 'Test Box64 release API and downloadable assets' in diagnostics_workflow, 'Diagnostics workflow must validate and download the Box64 bundle'
assert 'diagnostics-box64-bundle' in diagnostics_workflow, 'Diagnostics workflow must save the verified Box64 bundle'
assert 'Locate reusable successful diagnostics artifacts' in workflow, 'Production workflow must reuse validated diagnostics artifacts'
assert 'Delete all previous workflow runs and their artifacts' in workflow, 'Production workflow must clear previous runs only after a new APK is uploaded'
assert 'diagnostics-proot-arm64' in workflow and 'diagnostics-runtime-arm64' in workflow, 'Production workflow must restore validated PRoot and runtime artifacts'
assert 'actions: write' in workflow and 'deleteWorkflowRun' in workflow, 'Successful APK build must clear all older workflow runs'
assert 'cancel-in-progress: true' in workflow, 'A new workflow must be able to replace a stuck run'
assert 'text("◯", 22' in main_activity, 'App header must show the requested circle name'
assert 'addText("◯ " + BuildConfig.VERSION_NAME + " · ARM64"' in main_activity, 'About line must omit the version code and old product name'
assert 'First launch works offline' in main_activity, 'First use must work without a public runtime download'
assert '<string name="app_name">◯</string>' in strings, 'Launcher label must be the requested circle name'
assert 'app/src/main/assets/runtime-arm64.tar.xz' in workflow, 'Production APK must bundle the runtime asset'
assert 'Embed the verified runtime inside the APK' in workflow, 'Production workflow must embed the runtime'

manifest = ET.parse(root / 'app/src/main/AndroidManifest.xml').getroot()
assert manifest.find('application').get('{http://schemas.android.com/apk/res/android}label') == '@string/app_name'
ns = {'a': 'http://schemas.android.com/apk/res/android'}
assert manifest.find('uses-permission[@a:name="android.permission.INTERNET"]', ns) is not None
assert manifest.find('uses-permission[@a:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE"]', ns) is not None
service = manifest.find('application/service')
assert service is not None and service.get('{http://schemas.android.com/apk/res/android}foregroundServiceType') == 'specialUse'

# Original launcher icon is kept at Android's five standard densities.
import struct
expected_icons = {'mdpi': (48, 48), 'hdpi': (72, 72), 'xhdpi': (96, 96), 'xxhdpi': (144, 144), 'xxxhdpi': (192, 192)}
for density, size in expected_icons.items():
    png = root / f'app/src/main/res/mipmap-{density}/ic_launcher.png'
    assert png.is_file(), f'Missing launcher icon for {density}'
    data = png.read_bytes()
    assert data[:8] == b'\x89PNG\r\n\x1a\n' and struct.unpack('>II', data[16:24]) == size, f'Invalid {density} launcher icon size'

# No signing material is permitted in the public source archive.
for path in root.rglob('*'):
    if path.is_file() and (path.suffix.lower() in {'.p12', '.jks', '.keystore', '.apk'} or path.name in {'keystore-details.txt', 'keystore.properties'}):
        raise SystemExit(f'Private/build-only file must not be committed: {path}')
PY

unzip -tq vendor/box64-main.zip

# Confirm the supplied Box64 source version matches the notice.
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
unzip -q vendor/box64-main.zip -d "$TMP"
BOX_VERSION="$(awk '/BOX64_MAJOR/{major=$3} /BOX64_MINOR/{minor=$3} /BOX64_REVISION/{patch=$3} END{gsub(/[^0-9]/,"",major);gsub(/[^0-9]/,"",minor);gsub(/[^0-9]/,"",patch);print major "." minor "." patch}' "$TMP/box64-main/src/box64version.h")"
[[ "$BOX_VERSION" == "0.4.5" ]] || { echo "Unexpected bundled Box64 version: $BOX_VERSION" >&2; exit 1; }

echo "◯ 0.0.7 preflight: PASS (version, manifest, bundled runtime, scripts, and no private signing files)."
