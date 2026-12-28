#!/usr/bin/env bash
# Packs the app without Gradle. Works with a normal Android SDK or with aapt2 + dx/d8 found on the PATH.
# FLAVOR: "open" (default), "alpha" (another app id and icon, so it can sit next to the others) or "mine" (with all Switch engines, for one phone).
# needs: NDK, ANDROID_JAR (API 35+), LIBS (folder with libcore_*.so), ENGINES (made by get-engines.py), ADRENOTOOLS_DIR; optional KEYSTORE, KEY_ALIAS, KEY_PASS
set -euo pipefail
cd "$(dirname "$0")/.."; : "${NDK:?}" "${ANDROID_JAR:?}" "${LIBS:?}" "${ENGINES:?}" "${ADRENOTOOLS_DIR:?}"
FLAVOR=${FLAVOR:-open}; ID=com.retsyo.neonbox; NAME="Neon Box"; VER=1.1; CODE=1101
if [ "$FLAVOR" = alpha ]; then ID=com.retsyo.nbalpha; VER=1.7A; CODE=170; fi
AAPT2=${AAPT2:-aapt2}; W=${WORK:-build}; OUTAPK=${1:-NeonBox-$FLAVOR.apk}; rm -rf "$W/stage" "$W/classes" "$W/res"; mkdir -p "$W/stage/lib/arm64-v8a" "$W/classes" "$W/res"
STRIP=$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip
cmake -S native -B "$W/native" -G Ninja -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-33 -DANDROID_STL=c++_static -DCMAKE_BUILD_TYPE=Release -DADRENOTOOLS_DIR="$ADRENOTOOLS_DIR" -DCMAKE_POLICY_VERSION_MINIMUM=3.5 >/dev/null
cmake --build "$W/native" >/dev/null
for f in "$W"/native/libneonbox.so "$W"/native/adrenotools/src/hook/lib*.so; do "$STRIP" -s -o "$W/stage/lib/arm64-v8a/$(basename "$f")" "$f"; done
cp "$LIBS"/libcore_*.so "$W/stage/lib/arm64-v8a/"; cp "$ENGINES"/lib/*.so "$W/stage/lib/arm64-v8a/"
rm -rf "$W/assets"; cp -r app/assets "$W/assets"
python3 scripts/switch-catalog.py "$W/assets/systems.json" "$ENGINES/lib"
# a Switch engine compiled from its source brings no driver helpers of its own: they are the same as ours
if grep -q '"kind":"switch"' "$W/assets/systems.json" && [ ! -d "$ENGINES/assets/hooks/switch" ]; then mkdir -p "$W/assets/hooks/switch"; cp "$W"/stage/lib/arm64-v8a/lib{main_hook,file_redirect_hook,hook_impl,gsl_alloc_hook}.so "$W/assets/hooks/switch/"; fi
printf '{"id":"%s","name":"%s"}' "$FLAVOR" "$NAME" > "$W/assets/flavor.json"
rm -rf "$W/myres"; cp -r app/res "$W/myres"; if [ -d "app/flavors/$FLAVOR" ]; then cp -r "app/flavors/$FLAVOR/res/." "$W/myres/"; [ -f "app/flavors/$FLAVOR/icon.png" ] && cp "app/flavors/$FLAVOR/icon.png" "$W/assets/www/icon.png"; fi
sed -e "s/@ID@/$ID/g" -e "s/@NAME@/$NAME/g" -e "s/@VER@/$VER/g" -e "s/@CODE@/$CODE/g" app/AndroidManifest.xml > "$W/AndroidManifest.xml"
[ "$FLAVOR" = open ] || sed -i '/REQUEST_INSTALL_PACKAGES/d;/Only for newer versions of Neon Box itself/d' "$W/AndroidManifest.xml"   # only the published app updates itself
"$AAPT2" compile --dir "$W/myres" -o "$W/res/res.zip"
"$AAPT2" link -o "$W/base.apk" -I "$ANDROID_JAR" --manifest "$W/AndroidManifest.xml" -A "$W/assets" -A "$ENGINES/assets" --auto-add-overlay -R "$W/res/res.zip"
javac --release 8 -nowarn -Xlint:-options -cp "$ANDROID_JAR" -d "$W/classes" $(find app/java -name '*.java') 2>&1 | grep -E 'error' && exit 1 || true
if command -v d8 >/dev/null; then d8 --release --min-api 33 --lib "$ANDROID_JAR" --output "$W/stage" $(find "$W/classes" -name '*.class'); else dalvik-exchange --dex --min-sdk-version=26 --output="$W/stage/classes.dex" "$W/classes"; fi
cp "$W/base.apk" "$W/unaligned.apk"; ( cd "$W/stage" && zip -q -9 -r ../unaligned.apk classes.dex lib )
zipalign -f -p 4 "$W/unaligned.apk" "$W/aligned.apk"
KEYSTORE=${KEYSTORE:-$W/debug.jks}; KEY_ALIAS=${KEY_ALIAS:-neonbox}; KEY_PASS=${KEY_PASS:-neonbox-debug}
[ -f "$KEYSTORE" ] || keytool -genkeypair -keystore "$KEYSTORE" -storepass "$KEY_PASS" -keypass "$KEY_PASS" -alias "$KEY_ALIAS" -keyalg RSA -keysize 4096 -validity 12000 -dname "CN=Neon Box, O=Retsyo" 2>/dev/null
apksigner sign --ks "$KEYSTORE" --ks-pass "pass:$KEY_PASS" --key-pass "pass:$KEY_PASS" --ks-key-alias "$KEY_ALIAS" --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled true --out "$OUTAPK" "$W/aligned.apk"
apksigner verify --min-sdk-version 33 "$OUTAPK" && ls -la "$OUTAPK"
