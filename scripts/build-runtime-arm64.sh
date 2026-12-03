#!/usr/bin/env bash
set -euo pipefail

# This script is run inside an ARM64 Ubuntu 24.04 Docker container by GitHub Actions.
# It builds Linux Box64 for the ARM64 guest, prepares an Ubuntu ARM64 rootfs,
# installs OpenJDK 21 and the Box64 x86_64 library bundle, then creates the release asset.

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="$ROOT/.runtime-build"
BOX_SRC="$WORK/box64"
ROOTFS="$WORK/rootfs"
OUT="$ROOT/dist"

export DEBIAN_FRONTEND=noninteractive
apt-get update
apt-get install -y --no-install-recommends \
  build-essential cmake python3 git curl ca-certificates debootstrap xz-utils unzip \
  libzstd-dev libunwind-dev libcap-dev libssl-dev zlib1g-dev util-linux

cleanup_proc_mount() {
  if mountpoint -q "$ROOTFS/proc" 2>/dev/null; then
    umount "$ROOTFS/proc" || umount -l "$ROOTFS/proc" || true
  fi
}
trap cleanup_proc_mount EXIT

rm -rf "$WORK"
mkdir -p "$WORK" "$OUT"
unzip -q "$ROOT/vendor/box64-main.zip" -d "$WORK"
BOX_SRC="$WORK/box64-main"

# The supplied Box64 source archive is version 0.4.5.
cmake -S "$BOX_SRC" -B "$BOX_SRC/build" \
  -DARM64=ON \
  -DARM_DYNAREC=ON \
  -DBOX32=OFF \
  -DBOX32_BINFMT=OFF \
  -DNO_LIB_INSTALL=ON \
  -DNO_CONF_INSTALL=ON \
  -DNOGIT=ON \
  -DCMAKE_BUILD_TYPE=Release
cmake --build "$BOX_SRC/build" --parallel 2
BOX64_BIN="$BOX_SRC/build/box64"
if [[ ! -x "$BOX64_BIN" ]]; then
  BOX64_BIN="$(find "$BOX_SRC/build" -maxdepth 4 -type f -name box64 -perm -111 | head -n 1)"
fi
[[ -n "$BOX64_BIN" && -x "$BOX64_BIN" ]] || { echo "Box64 executable was not produced" >&2; exit 1; }

# Ubuntu 24.04 ARM64 guest. The workflow runs this container as ARM64 under QEMU.
mkdir -p "$ROOTFS"
debootstrap --arch=arm64 --variant=minbase noble "$ROOTFS" http://ports.ubuntu.com/ubuntu-ports
cp "$BOX64_BIN" "$ROOTFS/usr/local/bin/box64"
chmod 755 "$ROOTFS/usr/local/bin/box64"

# Java is the ARM64 Linux build; x86_64 Bedrock Dedicated Server runs through Box64.
mount -t proc proc "$ROOTFS/proc"
chroot "$ROOTFS" /usr/bin/env DEBIAN_FRONTEND=noninteractive /bin/bash -euc '
  apt-get update
  apt-get install -y --no-install-recommends \
    bash ca-certificates coreutils procps tzdata \
    openjdk-21-jre-headless \
    libstdc++6 libgcc-s1 libatomic1 zlib1g libcurl4t64 libssl3t64 libunwind8 libzstd1 libcap2
  apt-get clean
  rm -rf /var/lib/apt/lists/* /var/cache/apt/archives/*
'

# Add x86_64 Ubuntu libraries needed by Linux programs translated by Box64.
# Downloading these on the native GitHub runner avoids unreliable TLS transfers
# from inside the ARM64/QEMU container.
if [[ -n "${BOX64_BUNDLE_DIR:-}" ]]; then
  BUNDLE_ARCHIVE="$(find "$BOX64_BUNDLE_DIR" -maxdepth 1 -type f -name 'box64-bundle-x86-libs-*.tar.gz' -print -quit)"
  [[ -n "$BUNDLE_ARCHIVE" && -s "$BUNDLE_ARCHIVE" ]] || {
    echo "Pre-downloaded Box64 Ubuntu library archive is missing" >&2
    exit 1
  }
  BUNDLE_CHECKSUMS="${BUNDLE_ARCHIVE%.tar.gz}.sha256"
  [[ -s "$BUNDLE_CHECKSUMS" ]] || {
    echo "Pre-downloaded Box64 Ubuntu library checksums are missing" >&2
    exit 1
  }
  # The upstream .sha256 file is a manifest for files inside the extracted bundle.
  tar -xzf "$BUNDLE_ARCHIVE" -C "$ROOTFS"
  (
    cd "$ROOTFS"
    sha256sum --check --quiet "$BUNDLE_CHECKSUMS"
  )
else
  # Fallback for manual builds outside GitHub Actions.
  sed -i 's/bundle_name="box64-bundle-x86-libs${variant:+-${variant}}"/bundle_name="box64-bundle-x86-libs"/' "$BOX_SRC/bundle/box64-bundle-x86-libs.sh"
  DESTDIR="$ROOTFS" "$BOX_SRC/bundle/box64-bundle-x86-libs.sh" --install --variant ubuntu
fi

# Fail the CI run here rather than publishing a runtime that cannot execute
# its ARM64 Java runtime or the Box64 emulator itself.
chroot "$ROOTFS" /usr/bin/java -version
chroot "$ROOTFS" /usr/local/bin/box64 --version

# Keep proc available while validating the guest runtime, then unmount it before tar.
cleanup_proc_mount
if mountpoint -q "$ROOTFS/proc"; then
  echo "The proc filesystem is still mounted; refusing to archive the runtime rootfs." >&2
  exit 1
fi

# PRoot will create/update this file from Android's active network DNS servers at launch.
rm -f "$ROOTFS/etc/resolv.conf"
printf 'nameserver 1.1.1.1\nnameserver 8.8.8.8\n' > "$ROOTFS/etc/resolv.conf"

mkdir -p "$OUT"
rm -f "$OUT/runtime-arm64-v0.0.2.tar.xz" "$OUT/runtime-arm64-v0.0.2.tar.xz.sha256"
tar --numeric-owner --xattrs -C "$ROOTFS" -cJf "$OUT/runtime-arm64-v0.0.2.tar.xz" .
(
  cd "$ROOT"
  sha256sum "dist/runtime-arm64-v0.0.2.tar.xz" > "dist/runtime-arm64-v0.0.2.tar.xz.sha256"
)

echo "Runtime archive created:"
ls -lh "$OUT/runtime-arm64-v0.0.2.tar.xz" "$OUT/runtime-arm64-v0.0.2.tar.xz.sha256"
