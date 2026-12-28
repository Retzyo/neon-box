# Changelog

## 1.1

- Nintendo Switch and Switch 2 inside the app, with Hokkaido 0.8.1. The Switch 2 is an experiment: few games run. Both need the keys and the firmware from your own console, and a strong phone.
- After an update, Neon Box says which version it is now.

## 1.0

The first public version. It has everything from the test versions below, up to 1.7A, without the Nintendo Switch engines: Switch games open in the Eden app.

- Updates itself: while the menu is open and the phone is online, Neon Box looks for a newer version on GitHub. On Wi-Fi it is downloaded at once, on mobile data only after you say so. You confirm before it is installed.

## 1.7A

PlayStation 2:

- ARMSX2 3.1, a newer engine. Its shaders, game list and patches are part of it now, so nothing has to be copied before the first game.
- The engine's full log, which it turns on by itself, stays off while playing.
- "Console processor speed" has a new choice, Automatic: full speed, and lower only while the phone cannot keep up.

PlayStation 3:

- ARMSX3 1.10.2, a newer engine.
- Settings of their own for over 300 releases of games, as the ARMSX3 project found them. What you choose in the menu still wins.
- Effects are prepared in the way that works on Adreno. The one before could end a game before its first picture.
- Saved states cost speed all the time, so they are off until you turn on "Allow saving states". States you already have are kept.
- The engine takes 2 GB of memory for pictures at most, 3 GB on phones with 12 GB. Without a limit Android could close the game.

Nintendo Switch:

- A third engine, Hokkaido 0.8.1, for games of the Switch 2. It is an experiment, made for phones much newer than those most games here need. Neon Box takes it for these games by itself, and it can be chosen for any other.

## 1.6.2A

Nintendo Switch:

- A game that closes itself while starting no longer leaves a black screen: Neon Box says so, and compares the game's file with the original (every part is named after its own checksum, so no keys are needed).
- Compatible mode starts the game again as it should. In 1.6.1 the restart opened the Xbox screen instead and the game went down.
- The problem report says whether the game closed itself, with its code, and what the check of the file found. In Compatible mode the engine's log also lists what the game reads.

## 1.6.1A

Nintendo Switch:

- A newer engine, Lemon 2.1, compiled for Neon Box from its source. The one from before (Eden 0.2.1) is still there and can be chosen for a single game. Saves work in both; each keeps its own list of prepared effects, so the first start of a game takes longer once.
- "Send a problem report", on the Switch page and in the game menu: one zip with the engine's log and facts about the phone, without keys, saves or games. It goes to Download/Neon Box and to the app you choose; nothing is sent by itself.
- A game that shows no picture for a minute says so, and offers Compatible mode: slower, careful settings for that game. When the keys are older than the firmware, it says that instead.
- Pokémon Legends: Z-A goes on while an effect is being prepared, instead of stopping for it.
- Fast-forward waits for the first picture.
- The graphics driver can be chosen for each game. A newer Neon Turnip (Mesa 26.3.3) is in the list as a test; the usual one stays the same.
- The driver's finished shaders are kept apart for each driver, and Neon Box says when the chosen driver did not load.

## 1.6A

- PC games are gone: Windows, Wine and Box64 were taken out, and the app is less than half as big. What they left on the phone, with any saves in it, can be freed in Settings; nothing is deleted by itself.
- The app no longer asks to install other apps.
- A real keyboard works again on the ten built-in consoles.

Nintendo Switch:

- A page of its own: what is missing, the games, updates and add-ons, driver, saves.
- Games show their real name, version and cover. Updates and add-ons no longer show up as extra games, and are used from anywhere in the games folders.
- Keys and firmware are recognised under any name, also zipped together, and a wrong file gets a clear answer. What already lies in Download is offered with one tap.
- All saves can be copied to one zip in Download, and brought back from it.
- Each game has its own settings, with a line on what they do.
- Motion controls with the phone, and rumble for up to four controllers.
- Homebrew (.nro) starts without keys.
- Pausing or leaving while a game loads no longer freezes it, and there are clearer messages when a game does not start.
- A stuttering first start no longer makes the picture smaller for good. After a visit to another app the heavy threads go back to the fast cores.
- Games no longer look for a network that is not there; some did not start because of it.

## 1.5.2A

- Windows games would not have opened in 1.5.1A. An app for newer Android may not run a page of a file it has written to, and Wine does that with each of its files. Box64 never runs those pages itself, so it now goes on without that right.
- Without access to the files, "Scan" and removing a folder emptied the library, and a game was said to be gone. This hit updates from 1.5A and restored backups, because the older permission no longer counts. The games now stay, Android's page opens, and the scan is made on the way back.
- No grey band behind Android's three buttons in the menu.

## 1.5.1A

- Phones refused the installation with only "App not installed". Google Play Protect was turning the app away (`INSTALL_FAILED_VERIFICATION_FAILURE`). The app still said it was made for Android 9, and Play Protect objects to that on newer phones. It now says Android 15.
- The old number was there for Windows games: newer Android starts no programs from an app's own folder. Box64, the only one that was, now comes with the app's libraries.
- Access to the games is given on Android's own page for it, with one switch.

## 1.5A

- The app is called Neon Box in every build, with nothing after the name. Personal builds keep their own app id and their purple icon.

Installing things inside the app:

- System files, drivers and backups come in one after the other, with a bar, and every file gets an answer: what it was, or why it was not taken. It goes on when Android closes the menu's screen in the middle, and what an interrupted one leaves behind is cleared at the next start.
- Nothing starts without room for it, and the message says how much is missing. A file only appears when it is whole.
- A Switch backup never puts a save over one of this phone by itself. It asks once which ones to keep, and players of the backup become players here.
- Windows: a setup that was cut in the middle, by a full phone or by a closed app, clears up after itself and can be started again, and games installed inside an earlier one stay. The page says why when this phone cannot run it: a second user or work profile, or 16 KB memory pages. It cannot be removed while one of its games is open.
- Without Android System WebView, which draws the menu, the app says so and opens the place where it is turned on, instead of closing. The same when it keeps going down: after the third time in a minute the app stops starting over.
- PlayStation 3: the system software is kept when only the room was missing, and a package says so too.
- Android's own backup takes settings, library and saves. States, system files and memory cards go straight from phone to phone. Windows never goes, because a copy of it does not run, and neither do graphics drivers: a new phone starts with its own.

Games:

- Every console keeps its saves in a folder of its own: two games with the same name on two consoles shared one before. The first start brings the old save along.
- A graphics driver from outside that does not work is named as the reason. Before, this phone's own Vulkan got the blame and stayed off. A screen that goes off while a game opens is no reason either.
- Leaving in the first two seconds no longer replaces the state of the last session.
- PlayStation 2: a state that brings the game down stays in its slot.
- The menu and a running game no longer undo each other's changes to the settings.
- Neon Turnip is renewed together with the app, and a phone that did not say its GPU at once is asked again.

## 1.4A

- Saturn: both engines need a real BIOS, and one of them looked ready without it. The console page now asks for the file, and a game without it says which files are missing instead of blaming the game.
- Nintendo Switch in personal builds: what the separate Switch app had learned is now here. Each game is measured and the next start uses the picture size this phone keeps up with, over 200 games start with their known speed, the driver keeps its compiled shaders between sessions, the heavy threads stay on the fast cores (can be turned off), and a game that hangs the GPU starts in the stable mode next time.
- On screens above 1080 lines the Switch picture is enlarged by the screen's own hardware, not by the GPU.
- `scripts/get-switch.py` adds the Switch engine from an APK you already have, with Neon Turnip 26.3.2 r2.

## 1.3A

- Five new languages: Italian, Russian, Japanese, Korean and Simplified Chinese. The app follows the phone, or the language chosen in Settings.
- The engines now get that language too, each with its own code, so games that ask the console for its language speak it. The names of an engine's options are shown translated when the engine has them.
- Clock and battery over every game that runs in the app: beside the camera when the phone stands, in the corner above the buttons when it lies. It can be turned off in quick access, in Performance and in the game's own menu, under Screen.
- Settings: language, sounds, city lights, game folders, help and credits are now on one page, in the place of About.
- Home: all games are one touch away. Library: the tools for order, new search and folders sit together.
- Game page: Play, the last time and the time played are together at the top, and the settings of that game follow.
- A choice opens a list with every option in sight and the one in use marked. Sheets keep their title and an X to close while they scroll.
- The clock no longer breaks in two lines: with little room the battery number goes first. It follows the phone's choice of 12 or 24 hours.
- The phone's keyboard no longer covers what is being written.
- Controller: something is always selected when a page opens, and X and Y are offered only where they do something.
- The menu inside a game: a name goes to a second line only when it does not fit, and nothing behind the menu shows through.
- `scripts/get-sources.sh` no longer stops at a project without submodules.

## 1.2.2A

- Phones with Android's buttons on the screen: the bottom bar of the menu now stands above them, and the name and the clock stay below the camera. Android gives the size of its bars once, often before the menu can hear it, so the menu also asks when it starts.
- Menu: the rain stops on the pages where it cannot be seen, so a menu left open there no longer uses the processor.
- Library: with many games it opens and searches about three times faster. Drawn covers are lighter, and those out of sight wait.
- Coming back from a game: the library is read aside and each file only once, so the screen answers at once.
- Touch controls are drawn again only when they look different, not at every movement of a finger.
- A screenshot no longer freezes the controls while it is being saved.
- Looking for games asks the phone's storage about a third as often.

## 1.2.1A

- Downloads without a SHA-256 from GitHub are refused.
- Engine apps must carry the signature listed in the catalogue.
- The menu page has a content security policy: only the app's own scripts run.
- Zip files have a size limit when unpacked, and half-written files are removed.
- Windows programs see only their own folder by default (setting per game), and Neon Box asks before the first start of each program. This is not a sandbox.

## 1.2A

- BIOS: files an engine requires must now all exist. Sega Saturn needs only the file for the region of the disc, read from the disc header or from the file name.
- When no engine is ready, the one inside the app is chosen, so the message names the missing file.
- Automatic quality: uses Android's heat forecast, goes down before the phone slows itself, comes back slowly, remembers the level that lasts, and no longer blames a level for slowness caused by heat.
- Automatic quality: engines that change quality only at the next start move one step per session.
- Load no longer includes the time spent waiting for the screen.
- CPU: Android places the emulation thread. Choosing cores by hand is an experimental option, checked and undone when it does not help.
- Vulkan: showing a picture reuses its lists instead of asking for memory each frame.

## 1.1A

- Library folders can be changed, folders inside folders are read, languages.
