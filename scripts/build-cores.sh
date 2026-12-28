#!/usr/bin/env bash
# Builds every bundled engine for arm64-v8a from official sources.
# usage: NDK=/path/to/ndk SRC=/path/to/sources OUT=/path/to/jniLibs/arm64-v8a build-cores.sh [core...]
set -uo pipefail
: "${NDK:?}" "${SRC:?}" "${OUT:?}"; J=${J:-$(nproc)}; LOGS=${LOGS:-/tmp}
B=$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin; T=aarch64-linux-android33
export PATH=$B:$PATH PKG_CONFIG_LIBDIR=/nonexistent PKG_CONFIG_PATH=
MK="CC=$T-clang CXX=$T-clang++ AR=llvm-ar RANLIB=llvm-ranlib LD=$T-clang++ STRIP=llvm-strip"
NB="NDK_PROJECT_PATH=. APP_BUILD_SCRIPT=Android.mk NDK_APPLICATION_MK=Application.mk APP_ABI=arm64-v8a APP_PLATFORM=android-33 APP_SUPPORT_FLEXIBLE_PAGE_SIZES=true APP_STL=c++_static"
CM="-G Ninja -DCMAKE_TOOLCHAIN_FILE=$NDK/build/cmake/android.toolchain.cmake -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-33 -DANDROID_STL=c++_static -DCMAKE_BUILD_TYPE=Release -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON -DCMAKE_POLICY_VERSION_MINIMUM=3.5"
ndkb(){ ( cd "$1/jni" && "$NDK/ndk-build" $NB -j"$J" ); }
pick(){ # pick <name> <dir> ; installs the biggest libretro .so
  local f; f=$(find "$2" -name '*libretro*.so' -path "*${3:-}*" -printf '%s %p\n' | sort -n | tail -1 | cut -d' ' -f2-)
  [ -n "$f" ] && llvm-strip -s -o "$OUT/lib$1.so" "$f"; }
build(){ case $1 in
 nes)   ndkb $SRC/nestopia/libretro && pick core_nes $SRC/nestopia/libretro arm64;;
 snes)  ndkb $SRC/snes9x/libretro && pick core_snes $SRC/snes9x/libretro arm64;;
 gba)   cmake -S $SRC/mgba -B $SRC/mgba/b-a64 $CM -DBUILD_LIBRETRO=ON -DSKIP_LIBRARY=ON -DBUILD_QT=OFF -DBUILD_SDL=OFF -DUSE_DISCORD_RPC=OFF -DUSE_SQLITE3=OFF -DUSE_EDITLINE=OFF -DUSE_ELF=OFF -DUSE_JSON_C=OFF -DUSE_LUA=OFF -DENABLE_SCRIPTING=OFF && cmake --build $SRC/mgba/b-a64 -j$J --target mgba_libretro && pick core_gba $SRC/mgba/b-a64;;
 md)    ndkb $SRC/genplus/libretro && pick core_md $SRC/genplus/libretro arm64;;
 psx)   ndkb $SRC/pcsx && pick core_psx $SRC/pcsx arm64;;
 psxhd) cmake -S $SRC/swanstation -B $SRC/swanstation/b-a64 $CM && cmake --build $SRC/swanstation/b-a64 -j$J && pick core_psxhd $SRC/swanstation/b-a64;;
 n64)   ( cd $SRC/mupen/libretro/jni && "$NDK/ndk-build" $NB APP_ABI=arm64-v8a GLES3=1 -j"$J" ) && pick core_n64 $SRC/mupen/libretro arm64;;
 nds)   cmake -S $SRC/melondsds -B $SRC/melondsds/b-a64 $CM && cmake --build $SRC/melondsds/b-a64 -j$J && pick core_nds $SRC/melondsds/b-a64;;
 saturn) ndkb $SRC/beetlesaturn && pick core_saturn $SRC/beetlesaturn arm64;;
 saturnfast) ndkb $SRC/yabasanshiro/yabause/src/libretro && pick core_saturnfast $SRC/yabasanshiro/yabause/src/libretro arm64;;
 dc)    cmake -S $SRC/flycast -B $SRC/flycast/b-a64 $CM -DLIBRETRO=ON -DUSE_OPENMP=OFF && cmake --build $SRC/flycast/b-a64 -j$J && pick core_dc $SRC/flycast/b-a64;;
 n3ds)  sed -i 's/(defined(ANDROID) \&\& !defined(HAVE_LIBRETRO))/defined(ANDROID)/' $SRC/azahar/src/common/error.cpp   # upstream builds this engine for Android 5, we target 13
        cmake -S $SRC/azahar -B $SRC/azahar/b-a64 $CM -DENABLE_LIBRETRO=ON -DENABLE_LTO=OFF -DCITRA_USE_PRECOMPILED_HEADERS=ON && cmake --build $SRC/azahar/b-a64 --target azahar_libretro -j$J && pick core_n3ds $SRC/azahar/b-a64;;
 esac; }
mkdir -p "$OUT"
for c in ${@:-nes snes gba md psx psxhd saturn nds n64 saturnfast dc n3ds}; do
  s=$(date +%s); build $c >"$LOGS/$c.log" 2>&1
  if [ -f "$OUT/libcore_$c.so" ]; then echo "OK   $c $(du -h $OUT/libcore_$c.so | cut -f1) $(( $(date +%s)-s ))s"; else echo "FAIL $c"; fi
done
