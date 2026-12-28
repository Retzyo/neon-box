<p align="center"><img src="docs-icon.png" width="140" alt="Neon Box icon"></p>
<h1 align="center">Neon Box</h1>
<p align="center">Fifteen consoles in one free Android app, with a rainy neon city for a menu.<br>Made by Retsyo, <a href="mailto:retzyowork@gmail.com">retzyowork@gmail.com</a></p>

<p align="center"><a href="https://github.com/Retzyo/neon-box/releases/latest"><b>Download Neon Box</b></a></p>

**Android 13 or newer, 64-bit ARM.** English, Português (Brasil e Portugal), Español, Italiano, Русский, 日本語, 한국어, 简体中文.

Neon Box comes with no games, no BIOS files and no keys. Use dumps of the games and consoles you own.

![Menus: home, library, a game, Nintendo Switch](docs/screens/menus.png)

*Sample library with invented games.*

## Download and updates

1. On the phone, open the [latest release](https://github.com/Retzyo/neon-box/releases/latest) and download the file that ends in `.apk`.
2. Open it. Android asks once whether your browser may install apps.

Neon Box looks here for a newer version while its menu is open and the phone is online, at most once an hour. On Wi-Fi it downloads the new version by itself, on mobile data it asks first. It installs nothing before you say yes, and Android asks as well. Turn this off with "Update by itself" in Settings.

Older test versions are marked "Pre-release" on the [releases page](https://github.com/Retzyo/neon-box/releases). They install next to Neon Box as an app of their own and do not update themselves.

## Consoles

| Console | Engine | Where it runs |
|---|---|---|
| NES, Super Nintendo, Game Boy / Color / Advance | Nestopia UE, Snes9x, mGBA | inside Neon Box |
| Nintendo 64 | Mupen64Plus-Next (GLideN64 or ParaLLEl-RDP) | inside Neon Box |
| Nintendo DS | melonDS DS | inside Neon Box |
| Nintendo 3DS | Azahar | inside Neon Box |
| Mega Drive / Genesis, Master System, Game Gear, Sega CD | Genesis Plus GX | inside Neon Box |
| Sega Saturn | Beetle Saturn, YabaSanshiro | inside Neon Box |
| Dreamcast | Flycast | inside Neon Box |
| PlayStation | SwanStation, PCSX ReARMed | inside Neon Box |
| PlayStation 2 | ARMSX2 | inside Neon Box, needs your BIOS |
| PlayStation 3 (experimental, flagship phones) | ARMSX3 | inside Neon Box, needs Sony's system software |
| Xbox | hakuX | inside Neon Box |
| Wii U | Fractal (Cemu) | inside Neon Box |
| Nintendo Switch, Switch 2 (experimental, flagship phones) | Hokkaido | inside Neon Box, needs the keys and firmware from your own console |

The PlayStation 2, PlayStation 3, Xbox and Wii U engines are the unmodified libraries from their projects' own releases, driven by Neon Box's screen, controls and menu. The one change is a renamed Java package inside the Xbox engine's SDL library.

## What it does

- **A living-room menu.** Home with your recent games, a cover library with a tab for each console, a page for every game with its own settings, a main menu and a quick access panel. Everything works with touch or only with a controller. Games without a picture get a cover drawn by the app.
- **Fits itself to the phone.** It reads the GPU, memory and CPU, starts each game at a safe quality, then measures the real speed and moves up or down. A level that crashed or ran slowly on that phone is not tried again. Settings you choose by hand are never changed.
- **Graphics drivers.** On Adreno 6xx and newer, find and install Turnip drivers from inside the app, for the Vulkan engines.
- **Neon Upscale.** Snapdragon Game Super Resolution 1 on the final picture, on any GPU. This is upscaling, not DLSS and not frame generation. Also CRT, handheld-screen, sharp and smooth filters.
- **Controllers.** GameSir, Xbox, PlayStation, 8BitDo and other Android gamepads, up to four players, with remapping, analog triggers, vibration, battery level and a button tester. The whole app can be used from the controller.
- Save states, automatic resume, fast forward, rewind, disc changing, movable touch buttons, screenshots, and the time and battery in the corner of the game.

## Build

See [docs/BUILD.md](docs/BUILD.md). Twelve engines are built from the official sources pinned in [scripts/sources.lock](scripts/sources.lock), Hokkaido by [scripts/build-hokkaido.sh](scripts/build-hokkaido.sh); the four big ones come from the releases pinned in [scripts/get-engines.py](scripts/get-engines.py).

## Licence

Neon Box's own code is GPL-2.0-or-later, so it can be combined with engines under either version of the GPL. Every engine keeps its own licence, listed in [docs/CREDITS.md](docs/CREDITS.md). **Snes9x and Genesis Plus GX forbid commercial use, so Neon Box may not be sold or shipped with paid products.**

Neon Box is not affiliated with Nintendo, Sony, Sega, Microsoft or Valve.
