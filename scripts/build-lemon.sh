#!/usr/bin/env bash
# Personal builds only: compiles the newer Switch engine, Lemon 2.1.0 (GPL-3.0-or-later, https://github.com/Ghael-V/Lemon-Project, commit ea9941df9), so that it answers to the names Neon Box uses.
# usage: NDK=... build-lemon.sh LEMON_SOURCE OUT.so     (the source folder is changed; needs CMake 3.31+, ninja, about 2 GB and an hour or so)
# What is changed: the package name is the one of Eden, the online rooms and the desktop sound output are left out, the log keeps its old name, and the library sets itself up when it is loaded (scripts/lemon/neonbox.patch).
set -euo pipefail
: "${NDK:?}"; HERE=$(cd "$(dirname "$0")" && pwd); SRC=$(cd "$1" && pwd); OUT=$(realpath -m "$2"); cd "$SRC"
if ! grep -q org_yuzu_yuzu_1emu src/android/app/src/main/jni/native.cpp; then
  grep -rlE 'dev/lemon/lemon_emu|dev_lemon_lemon_1emu|LemonInputDevice' src/common/android src/android/app/src/main/jni | xargs sed -i 's#dev/lemon/lemon_emu#org/yuzu/yuzu_emu#g; s#dev_lemon_lemon_1emu#org_yuzu_yuzu_1emu#g; s#LemonInputDevice#YuzuInputDevice#g'
  patch -p1 < "$HERE/lemon/neonbox.patch"
fi
cmake -S . -B build-neonbox -G Ninja -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-31 -DANDROID_STL=c++_shared -DCMAKE_BUILD_TYPE=Release -DENABLE_QT=0 -DENABLE_WEB_SERVICE=1 -DANDROID_ARM_NEON=true -DYUZU_USE_CPM=ON -DCPMUTIL_FORCE_BUNDLED=ON -DYUZU_USE_BUNDLED_FFMPEG=ON -DBUILD_TESTING=OFF -DYUZU_TESTS=OFF -DDYNARMIC_TESTS=OFF -DENABLE_UPDATE_CHECKER=OFF
cmake --build build-neonbox --target lemon-android
"$NDK"/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip --strip-all -o "$OUT" build-neonbox/src/android/app/src/main/jni/liblemon-android.so
