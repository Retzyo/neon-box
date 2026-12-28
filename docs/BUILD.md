# Building Neon Box

Linux, about 12 GB of disk, Java 17+, CMake, Ninja, NASM, zip, and Android NDK r29 plus an Android SDK platform (35 or newer).

```sh
scripts/get-sources.sh ~/nb-src                                   # official sources at the pinned commits
export NDK=/path/to/android-ndk-r29 SRC=~/nb-src OUT=~/nb-libs
scripts/build-cores.sh                                            # one to two hours; one engine: build-cores.sh snes
scripts/get-engines.py ~/nb-engines                               # PS2, PS3, Xbox and Wii U libraries, checked by SHA-256
export ENGINES=~/nb-engines ANDROID_JAR=$ANDROID_HOME/platforms/android-35/android.jar LIBS=$OUT ADRENOTOOLS_DIR=$SRC/adrenotools
export PATH=$ANDROID_HOME/build-tools/35.0.0:$PATH                # aapt2, d8, zipalign, apksigner
scripts/build-apk.sh NeonBox.apk
```

`FLAVOR` picks the build: `open` (default), `alpha` (app id `com.retsyo.nbalpha`, purple icon, for trying a version next to the released one) or `mine` (for one phone, with the Switch engine). All of them are called Neon Box.

The app targets Android 35. Google Play Protect refuses to install an app whose target is more than two versions behind Android's own, so keep it current. From target 29 on Android starts no program that lies in an app's own folder: everything that runs has to be a library of the app.

Set `SWITCH_APK=/path/to/your.apk` before `get-engines.py` to build a personal version with the Switch engine from an APK you already have. Nothing is downloaded for it, and public releases are built without it. `scripts/get-switch.py ENGINES_DIR your.apk [engine.so...]` does only this step.

The Switch comes with three engines. The usual one is Lemon 2.1.0, compiled from its source by `scripts/build-lemon.sh` (what is changed in it: `scripts/lemon/neonbox.patch`); set `SWITCH_LEMON=/path/to/liblemon-android.so` before `get-engines.py`, or give it as the third word of `get-switch.py`. The Eden of your APK can be chosen for a single game. Games of the Switch 2 (their id begins with 04) get Hokkaido 0.8.1, compiled by `scripts/build-hokkaido.sh`; set `SWITCH_HOKKAIDO=/path/to/libhokkaido-android.so`. Without the Lemon file the app uses Eden for everything.

`app/assets/ps3-games.txt` holds the settings single PlayStation 3 games need. `python3 scripts/ps3-games.py ARMSX3_SOURCE app/assets/ps3-games.txt` writes it again from a newer ARMSX3. The driver it adds and how that was built: `drivers/neon-turnip/`.

Without `KEYSTORE`, `KEY_ALIAS` and `KEY_PASS` the APK is signed with a throwaway key. **Never commit the release key.** Updates only install over a version signed with the same key.

## Tests

```sh
javac -d /tmp/t app/java/com/retsyo/neonbox/{Util,AutoTune,BiosRule,Lang,Phone,Pads,Scan,SwitchFiles,Bios,Backup,PadState,SwitchRecipe,SwitchEngine,Report,PsTune}.java tests/{Logic,Shelf,Tuner}Test.java && java -cp /tmp/t com.retsyo.neonbox.LogicTest /tmp/nb-data && java -cp /tmp/t com.retsyo.neonbox.ShelfTest /tmp/nb-shelf && java -cp /tmp/t com.retsyo.neonbox.TunerTest
python3 tests/flow.py                       # menus, needs playwright; the letters of Japanese, Korean and Chinese come from the PC (Noto Sans CJK is what phones use)
python3 tests/check_catalog.py              # consoles, engines and texts: nothing missing in any language
python3 tests/check_apk.py NeonBox.apk $NDK # audits the finished APK
python3 tests/check_switch_pack.py          # what get-switch.py takes from an APK, and what it changes
python3 tests/check_switch_bridge.py classes.dex libyuzu-android.so EDEN_SOURCE  # and again with the other two and their changed sources: every name and signature the Switch engine and the app share
g++ -std=c++20 -I native -I native/include tests/engine/pin_test.cpp native/perf.cpp -o /tmp/pin -lpthread && /tmp/pin   # which threads go to the fast cores
```

`tests/padsim` draws the touch controls of every console on a PC and checks that none overlap, what a touch sends to the game, and that they are only drawn again when they look different. It needs the `org.json` library:

```sh
javac -d /tmp/p -cp json.jar $(find tests/padsim -name '*.java') app/java/com/retsyo/neonbox/{PadView,Pads}.java && java -cp /tmp/p:json.jar com.retsyo.neonbox.PadSim /tmp/pads.png
```

`tests/check_bridges.py` compares every native function and callback with the big engines' sources; clone them at the tags in CREDITS.md as `s_armsx2`, `s_armsx3`, `s_hakux`, `s_fractal`.

`tests/engine` checks that the names of an engine's options arrive in the language of the app, and what happens when the screen goes off or the person leaves while a game opens:

```sh
gcc -w -shared -fPIC -I native/include tests/engine/options_core.c -o /tmp/options_core.so
g++ -std=c++20 -w -I native -I native/include tests/engine/options_test.cpp native/engine.cpp native/audio.cpp native/perf.cpp -o /tmp/options_test -ldl -lpthread && /tmp/options_test /tmp/options_core.so
g++ -std=c++20 -w -I native -I native/include tests/engine/window_test.cpp native/engine.cpp native/audio.cpp native/perf.cpp -o /tmp/window_test -ldl -lpthread && /tmp/window_test /tmp/options_core.so /tmp/window.state
```

`native/host_test.cpp` runs any engine on a PC without a screen and saves the picture as PNG.

## How it fits together

- `app/assets/www`: the menus, local HTML only.
- `app/java`: library, controllers, drivers, tuning. `GameActivity` runs in its own process, so an engine crash never closes the menu.
- `Engine`: what the game screen (`Play`) asks of any console. `Ps2`, `Ps3`, `WiiU` and `Xbox` adapt the big engines; the classes under `kr/`, `com/armsx*`, `dev/`, `com/rfandango` and `org/libsdl` have names their libraries require.
- `native`: loads one engine at a time and gives it video (OpenGL ES or Vulkan), sound and input.
- `app/assets/systems.json`: consoles, engines, quality levels, system files.
- `app/assets/lang.json`: the texts, written by `scripts/make-lang.py` (run it from `app/assets`). English, Brazilian Portuguese and Spanish are in the script, European Portuguese follows from the Brazilian (`scripts/pt_pt.py`), and every other language has its own file in `scripts/lang`. A new language also needs its name in `TONGUES` (`app.js`) and the codes the engines use in `Lang.java`; `tests/check_catalog.py` tells what is missing.

## Publishing a version

The app finds its own updates among the releases of this repository (`Update.java`). For each new version:

1. Raise `VER` and `CODE` of the open build in `scripts/build-apk.sh`. `VER` is whole numbers with dots (1.1, 1.2), `CODE` always goes up.
2. Build with `KEYSTORE`, `KEY_ALIAS` and `KEY_PASS` of the release key. Always the same key: Android and Neon Box refuse an update signed with another one. Never commit the key.
3. Make a release with the version as its tag (`1.1`) and attach the file as `NeonBox-1.1.apk`. Drafts and pre-releases are not offered to anyone.
