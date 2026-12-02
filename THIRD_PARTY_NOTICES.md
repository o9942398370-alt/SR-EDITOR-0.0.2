# Third-party notices

## Box64

- Project: https://github.com/ptitSeb/box64
- Version in supplied source archive: 0.4.5
- Source archive: `vendor/box64-main.zip`
- License text: `vendor/BOX64-LICENSE`

## PRoot / Android native loader

- Project source used by CI: https://github.com/DroidNative/DroidNativeApp
- Pinned source revision: `fa591010d6e33adbf5a79178b874fd4abdc58931`
- PRoot fork: https://github.com/DroidNative/proot
- The Android `libproot.so` and `libproot-loader.so` binaries are built from that pinned public source in `.github/workflows/build.yml`; they are not checked into this source ZIP.
- License: GPL-2.0; the license and PRoot contributor attribution are included at `LICENSES/PRoot-COPYING`. The corresponding source is publicly available at the pinned revision in the links above; the GitHub Actions build checks out that same revision before compiling the native libraries.

## AndroidX DocumentFile and Apache Commons Compress / XZ

The Gradle dependencies are declared in `app/build.gradle` and retain their upstream licenses and notices.

## Input files not copied into this project

- `proot-distro-master.zip` is the Python management front end for a Termux PRoot environment, not the native PRoot executable needed by a standalone Android APK. The CI workflow builds the Android-native PRoot/loader from the pinned DroidNative source instead.
- `cmake-4.5.1.tar.gz` is not needed in the project archive: the Linux CI build installs CMake from Ubuntu packages, and the supplied Box64 source requires an older CMake baseline.
- The Termux `.apks` installer, old APK, PKCS12 key and keystore details are deliberately not shipped in the Git repository. The keystore remains local for APK signing only.
