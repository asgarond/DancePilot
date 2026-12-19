# DancePilot

Offline Android music player for dance evenings: titles sorted by dance, random favourites per dance, stored dance
orders and playlists, live tempo change without pitch change, and a stereo waveform. The app's language is German.

Status 2026-12-19, version 0.3.0 (debug builds only so far).

## Build and install

| | |
|---|---|
| Package | `de.dancepilot` |
| Android | 8.0 or newer (minSdk 26), targetSdk / compileSdk 37 |
| ABIs | arm64-v8a, armeabi-v7a (the tempo stage is native code) |
| JDK | 21 |
| NDK | 24.0.8215888 (ndk-build; CMake is not needed) |

```
git clone --recurse-submodules <repo>
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # unit tests
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The Rubber Band Library (v4.0.0) is a git submodule in `app/src/main/cpp/rubberband`. Without
`--recurse-submodules`, run `git submodule update --init` before building.

## Permissions

| Permission | What for | When asked |
|---|---|---|
| Music folder (Storage Access Framework) | reading the music, writing newly added titles | choosing the folder in the settings |
| Nearby devices (`BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`, `BLUETOOTH_ADVERTISE`) | speaker window, settings transfer | once at start, and in the speaker window |
| Location (Android 11 and older only) | Bluetooth search needs it there | as above |
| Foreground service, wake lock | music goes on with the screen off | no question |

The app has no internet permission.

## First start

1. Settings (gear, top right) → "Musikordner auswählen" → pick the folder with the music.
2. The app reads all files. A title belongs to a dance through its **genre tag** (e.g. "Slow Waltz", "Wiener Walzer",
   "Cha Cha"); titles without a recognised dance are counted but not listed. See [docs/BPM_UND_TAGS.md](docs/BPM_UND_TAGS.md).
   Without a dance in the tag, the start of the file name counts ("Rumba - Title - Artist.mp3", also "RBA - ..."), then
   the name of the folder.
3. After choosing the folder the app offers to tidy it: missing dance folders are created, recognised titles move into
   the folder of their dance, are renamed to "Dance - Title - Artist" and get the dance as genre tag. Nothing changes
   without a confirmation.
4. Long press a dance tile to see all its titles; set favourites with the star. Only favourites are drawn at random.

## Using the app

The screen has three mode buttons on top, the content in the middle, twelve dance tiles at the right edge
(Standard left, Latin right) and the player at the bottom. On a tablet in landscape the player is a column at the right
with the cover of the playing file.

### Sofort Tanzen
Tap a dance tile: a random favourite of that dance is added to the queue (no repeat while others are left). Tap an
entry for ▶ ▲ ▼ ✕. Long press and drag up or down to move it; long press and slide left past a third of the width to
remove it (the row turns red). The queue survives a restart, paused at the same place.

**Endless shuffle:** with "Sofort Tanzen" chosen, hold its button. It fills from left to right in 3 seconds; then the
queue is replaced and music plays without end: fast dances (Viennese Waltz, Quickstep, Paso Doble, Samba, Cha-Cha-Cha,
Jive, Mambo) and slow ones (Slow Waltz, Tango, Slow Foxtrot, Rumba, Bachata) take turns, never the same dance twice in
a row, a random favourite each. While it runs the button stays filled; hold it again for 3 seconds to end it. "Liste
leeren" or starting a sequence or playlist ends it too.

### Sequenz
Five registers of dance orders (dances, not titles). Tap tiles to build the order, "Speichern", "Start" draws a random
favourite for every dance. Long press a register to clear it.

### Playlist
Five registers of fixed titles. A tile opens the titles of that dance; "+" adds one. Move and remove entries like in the
queue. "Start" plays exactly these titles.

### Player
Times, the saved tempo, the waveform (tap or drag to jump), back, play/pause, stop, next and the play mode
(play all → repeat one → stop after each title). "+/−" opens the tempo window: minus/plus change the tempo at once with
the pitch unchanged, "Speichern" keeps it for this title, closing without saving goes back. The
title list of a dance has the same "+/−" next to each star.

### Announcement
"Ansage" in the settings lets a voice call out the dance when a title starts; the music is turned down meanwhile. The
recordings are licensed and not in this repository: put your own as `app/src/main/assets/announce/<code>.mp3` (SWZ, TGO,
VWZ, ...). Without them the app works, but stays silent here.

### Speakers
The speaker symbol next to the gear is blue while an external output (Bluetooth speaker, Ultimate Ears included, cable,
USB) is connected. Tapping it searches for Bluetooth speakers nearby and pairs a new one; already paired ones are
connected through the Android Bluetooth settings. Ultimate Ears special functions (PartyUp, volume, battery) are not
built in; see [docs/UE_APK_ANALYSE.md](docs/UE_APK_ANALYSE.md).

### Settings
- Music folder (tap the box for details), "Ordner neu prüfen", "Titel hinzufügen" (copies picked files into the folder
  of their dance and tags them).
- "Zuordnung ändern": files a title under another dance. A dance tile lists its titles; ↻ asks for the new dance and,
  after a confirmation, rewrites the genre tag and moves the file into the folder of that dance. Favourite, tempo and
  playlists stay.
- Keep the screen on while music plays.
- "Daten übertragen": tempos, favourites, sequences and playlists to another device, by Bluetooth (the other device has
  DancePilot open and is asked: decline / take all / only titles not adjusted there) or as a text file.

## Documentation

- [docs/ARCHITEKTUR.md](docs/ARCHITEKTUR.md): modules, data, playback, Bluetooth transfer
- [docs/BPM_UND_TAGS.md](docs/BPM_UND_TAGS.md): dance from tags, tempo detection, tempo change, what is written to files
- [docs/TESTPLAN.md](docs/TESTPLAN.md): tests and their results, open hardware tests
- [docs/BEKANNTE_EINSCHRAENKUNGEN.md](docs/BEKANNTE_EINSCHRAENKUNGEN.md): known limits
- [docs/UE_APK_ANALYSE.md](docs/UE_APK_ANALYSE.md): analysis of the Ultimate Ears app
- [Tanzzirkel_Android_App_Claude_Code_Spezifikation.md](Tanzzirkel_Android_App_Claude_Code_Spezifikation.md): the original specification

## Licence

Copyright (C) 2026 Demios Trading

DancePilot is free software: you can redistribute it and/or modify it under the terms of the GNU General Public
License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later
version. It is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied
warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See [LICENSE](LICENSE) for the full text.

Why the GPL: the tempo stage uses the Rubber Band Library, which is licensed under the GPL v2 or later. The app is
therefore given away free and with its source code (decision 2026-12-12); version 3 is used because the Apache 2.0
libraries below are compatible with GPL v3 only.

Libraries used: Rubber Band Library (GPL v2+), AndroidX / Jetpack Compose, Media3, Room, DataStore (Apache 2.0),
jaudiotagger (LGPL). Whoever receives the app must be able to get its source code as well.
