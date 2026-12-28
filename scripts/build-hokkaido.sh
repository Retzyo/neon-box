#!/usr/bin/env bash
# Personal builds only: compiles the Switch 2 engine, Hokkaido 0.8.1 (GPL-3.0-or-later, https://github.com/pavelgajdo/Hokkaido, tag android-0.8.1, commit 6802ad46d5), as a library with a name of its own.
# usage: NDK=... build-hokkaido.sh HOKKAIDO_SOURCE OUT.so     (the source folder is changed; needs CMake 3.31+, ninja, about 3 GB and an hour or so)
# What is changed: the library's name, the desktop sound output is left out, and the library sets itself up when it is loaded (scripts/hokkaido/neonbox.patch). Its second engine, Banana Native, is a separate program and not part of this.
set -euo pipefail
: "${NDK:?}"; HERE=$(cd "$(dirname "$0")" && pwd); SRC=$(cd "$1" && pwd); OUT=$(realpath -m "$2"); cd "$SRC"
grep -q hokkaido-android src/android/app/src/main/jni/CMakeLists.txt || patch -p1 < "$HERE/hokkaido/neonbox.patch"
cmake -S . -B build-neonbox -G Ninja -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-31 -DANDROID_STL=c++_shared -DCMAKE_BUILD_TYPE=Release -DENABLE_QT=0 -DENABLE_WEB_SERVICE=1 -DANDROID_ARM_NEON=true -DYUZU_USE_CPM=ON -DCPMUTIL_FORCE_BUNDLED=ON -DYUZU_USE_BUNDLED_FFMPEG=ON -DBUILD_TESTING=OFF -DYUZU_TESTS=OFF -DDYNARMIC_TESTS=OFF -DENABLE_UPDATE_CHECKER=OFF
cmake --build build-neonbox --target yuzu-android
"$NDK"/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip --strip-all -o "$OUT" build-neonbox/src/android/app/src/main/jni/libhokkaido-android.so
