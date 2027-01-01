#!/usr/bin/env bash
# Build with Android NDK r29 on Linux. Stockfish is an unmodified separate UCI executable.
set -euo pipefail
cd "$(dirname "$0")/.."
if [ -z "$ANDROID_NDK_HOME" ]; then echo 'Set ANDROID_NDK_HOME to the NDK r29 folder.'; exit 1; fi
export PATH="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin:$PATH"
top=$PWD
compile() {
  local abi=$1 arch=$2 triple=$3
  local dst="$top/app/src/main/jniLibs/$abi"
  local tmp="$top/build/native/$abi"
  mkdir -p "$tmp" "$dst"
  cp -R third_party/stockfish/src/. "$tmp/"
  if [ "$mode" != vision ]; then
    make -C "$tmp" -j4 all COMP=ndk ARCH="$arch" CXX="$triple"26-clang++ \
      EXTRACXXFLAGS="-DNNUE_EMBEDDING_OFF -fPIE" \
      EXTRALDFLAGS="-pie -Wl,-z,max-page-size=16384,-z,relro,-z,now"
    llvm-strip -o "$dst/libstockfish.so" "$tmp/stockfish"
  fi
  if [ "$mode" != engine ]; then
    "$triple"26-clang++ -std=c++17 -O3 -ffast-math -fPIC -shared -static-libstdc++ \
       -Wl,-z,max-page-size=16384,-z,relro,-z,now -Wl,-soname,libvision.so \
       -fvisibility=hidden -o "$dst/libvision.so" app/src/main/cpp/vision.cpp
    llvm-strip "$dst/libvision.so"
  fi
  echo "Listo $abi"
}
mode=all
if [ "$#" -gt 0 ]; then mode=$1; fi
compile x86_64 x86-64-sse41-popcnt x86_64-linux-android
compile arm64-v8a armv8 aarch64-linux-android
compile armeabi-v7a armv7-neon armv7a-linux-androideabi
