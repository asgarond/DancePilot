# Architecture

Status 2026-12-12. Kotlin, Jetpack Compose, one activity, no dependency-injection framework.

## Packages (`app/src/main/java/de/dancepilot`)

| Package | Content |
|---|---|
| `domain` | Plain Kotlin without Android: dances and their tag aliases (`DanceType`), tempo ranges and detection (`TempoDetector`), favourite draw (`FavoritePicker`), dance order of the endless shuffle (`EndlessShuffle`), sequences, playlists, play mode, saved queue, settings bundle and import rules (`SettingsTransfer`). Unit-tested. |
| `data` | Room database (`TrackEntity`, `TrackDao`), DataStore settings (`SettingsStore`), folder walk and import (`MusicScanner`, `LibraryImporter`), adding titles (`TrackAdder`), moving a title to another dance (`TrackReassigner`), settings export/import (`SettingsExchange`). |
| `metadata` | Tag reading: a small own ID3v2 reader for MP3 (`Id3Reader`), jaudiotagger for the other formats and for writing (`TagFile`). |
| `media` | Playback service, tempo stage (Rubber Band), waveform and tempo measurement, cover, audio outputs, Bluetooth speakers, Bluetooth settings link. |
| `ui` | Screens and view models, the HUD components and theme. |

Native code: `app/src/main/cpp/tempo_jni.cpp` (JNI wrapper) and the Rubber Band submodule, built with ndk-build
(`Android.mk`, `Application.mk`) into `libdancepilot_tempo.so`.

## Data

**Room, table `tracks`** (one row per file, key = document URI): file facts (name, size, date, title, artist, album,
genre text, dance code, BPM tag) and the user's data (favourite, measured BPM `bpmBase`, saved BPM `bpmSaved`). A
re-scan updates the file facts and never resets the user's data; files that are gone are marked `available = false`, not
deleted, so they come back with their data.

**DataStore `settings`**: music folder URI, play mode, keep-screen-on, five sequences (name + dance codes), five
playlists (name + track ids), the saved queue (entries, index, position).

## Playback

`PlaybackService` (Media3 `MediaSessionService`) owns the only `ExoPlayer`; the queue lives there. The UI talks to it
through a `MediaController` in `PlayerViewModel`. Lock screen and notification controls come from the media session.

- **Tempo:** a custom `AudioProcessorChain` (`TempoRenderersFactory`) puts `RubberBandAudioProcessor` in the audio sink.
  `player.setPlaybackSpeed()` is the tempo; pitch stays at 1. Rubber Band runs with the R3 engine (`OptionEngineFiner`,
  real-time, channels together); the start delay is skipped so the music does not shift. Near speed 1 the stage passes
  the audio through untouched.
- **Saved tempo:** whenever a title becomes current, the service applies its `playSpeed = bpmSaved / originalBpm`.
- **Announcement:** `DanceAnnouncer` listens to the service's player and plays `assets/announce/<code>.mp3` in a second
  player without audio focus when a title starts; the music volume is turned down meanwhile. Missing files are skipped.
- **Queue restore:** the service saves the queue after every change, on pause, every 5 s while playing and on destroy,
  and restores it paused on the next start (titles whose files are gone are left out).
- **Endless shuffle:** a DataStore flag (`SettingsStore.endless`). The UI only sets or clears it; the service, when it
  is switched on, replaces the queue and plays, and on every timeline change or track change keeps 2 titles waiting
  after the current one (dance from `EndlessShuffle`, title from `FavoritePicker`) and drops all but the last 10
  played. So it goes on with the screen off or the app closed. `clear()`, sequences and playlists clear the flag first.
- **Preview:** listening to a title in a list uses a second, short-lived `ExoPlayer` in the view model, so the queue
  stays as it is.

## Waveform, tempo measurement, cover

`WaveformLoader` decodes a title once (MediaExtractor + MediaCodec) into loudness per slice for both channels
(`LoudnessCollector`) and, if the title has no usable BPM tag, measures the tempo (`TempoDetector`). The waveform is
cached per file (size + date). `CoverLoader` reads the embedded picture (only in the tablet layout).

## Layout

`MainScreen` uses `BoxWithConstraints`: wider than tall and at least 720 dp → two panes (content 62 %, player column
38 %), signalled to the tiles through `LocalWideLayout`. Otherwise the player sits at the bottom. Text shrinks before it
wraps (`TextAutoSize`).

## Bluetooth

- **Speakers** (`AudioOutputs`, `BluetoothSpeakers`): outputs from `AudioManager.getDevices` plus `AudioDeviceCallback`
  (no permission needed); discovery, pairing and the A2DP proxy for the speaker window. Android does not let an app
  connect an already paired speaker, so the window opens the system settings for that.
- **Settings transfer** (`SettingsLink`): Bluetooth Low Energy, no pairing. While the app is open, `SettingsReceiver`
  advertises the DancePilot service UUID and runs a GATT server with one writable "inbox" characteristic.
  `SettingsSender` scans for that UUID, connects, asks for MTU 517 and writes frames: header (length + sender name), data
  chunks of at most 511 bytes, end mark. The payload is the gzip'ed text form of `SettingsBundle`. The receiver shows
  the question (`TransferDialogs`); `planImport` works out the changes, `SettingsExchange` writes them.

Titles are matched between devices by dance, title and artist (case and extra spaces ignored), because database ids
differ.

## Tests

Unit tests in `app/src/test` cover the `domain` package, the ID3 reader and tag writing. Results:
[TESTPLAN.md](TESTPLAN.md).
