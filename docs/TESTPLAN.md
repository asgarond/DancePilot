# Test plan and results

Status 2026-12-12, main at `d088d17`.

## Unit tests

`./gradlew testDebugUnitTest` — 52 tests, all green on 2026-12-12.

| Class | Tests | Covers |
|---|---|---|
| `DanceTypeTest` | 7 | tile columns, Paso Doble, genre tags from the user's files, case and dashes, "Walzer" = Viennese Waltz, unknown genre, multi-value genre |
| `SettingsTransferTest` | 8 | bundle round trip (tabs, backslashes, gzip), foreign text rejected, title key, import "all" and "only unadjusted", missing titles |
| `SavedQueueTest` | 6 | queue round trip, broken text, index clamping, titles whose files are gone |
| `Id3ReaderTest` | 5 | title/artist/album/genre/BPM, unknown frames skipped, numeric genre codes, no ID3v2, truncated tag |
| `EndlessShuffleTest` | 4 | fast and slow take turns, no dance twice in a row, every dance of a group before a repeat, one group or one dance only |
| `FavoritePickerTest` | 4 | no favourites, every favourite before repeating, single favourite, no direct repeat |
| `LoudnessCollectorTest` | 4 | average per slice and channel, single peaks, values in range; play mode button cycle |
| `TrackNameTest` | 4 | library naming scheme, downloads as "artist - title", names without separator, names the SD card accepts |
| `TagFileTest` | 3 | written tags read back in every format, the scan reads a written MP3, empty artist |
| `TempoDetectorTest` | 3 | synthetic beats in every dance range, half/double tempo decided by the range, silence and very short sound |
| `DanceSequenceTest` | 2 | order and repeated dances survive storing, broken content |
| `PlaylistTest` | 2 | exact order survives storing, broken content |

## Checked by hand on devices

Devices: Galaxy A53 (Android 16, portrait), Galaxy Tab A9+ (SM-X210, landscape 1280×800 dp). "OK" = seen working by the
user or on a screenshot.

| Function | Result |
|---|---|
| Music folder, import, titles per dance, favourites | OK (A53, Tab) |
| Sofort Tanzen: tiles, random favourites, row buttons | OK |
| Sequences and playlists, five registers each, long press clears a register | OK |
| Player, waveform, play modes | OK |
| Tempo change and saving; Rubber Band R3 at 190 → 180 BPM ("Perfect") | OK, clean in the listening test |
| Speaker symbol grey/blue, Bluetooth search and pairing | OK (A53) |
| Music folder box folds | OK |
| Tablet landscape: two panes, player column, cover at the top | OK (Tab, cover only checked with one title) |
| Settings transfer by Bluetooth A53 → Tab | OK (after fixing the 512-byte write limit) |
| Queue restore after force-stop | OK (A53) |
| Drag to move, slide left to remove (queue, playlist) | OK |
| Galaxy A8 (Android 9, about 320 × 600 dp): lower player on short screens, plain ▶, "Downloads" label, plurals | OK (screenshots over adb) |
| Settings transfer as a file: export, import "all" (a removed favourite came back) | OK (A53) |
| Endless shuffle: 3-second hold, fast/slow in turn, refill on skipping, ending by holding | OK (A53, Tab) |
| Tempo window from the title list ("+/−" next to the star) | installed on the A53 (0.2.0), released by the user |
| Announcement of the dance at the start of a title | installed on the A53 (0.2.0), released by the user |
| "Zuordnung ändern": Slow Waltz → Rumba → Slow Waltz with a real title | OK (A53): name, folder and genre restored, audio bit-identical to a backup |

## Open

- Import from a file with "only unadjusted titles" and with tempo values.
- Endless shuffle over a long time with the screen off (queue trimming).
- Transfer in the other direction and with a large library (many playlists, several hundred titles).
- Transfer to a device on Android 11 or older (location permission path).
- Layout on the Galaxy A3 (360×640 dp).
- "Zuordnung ändern" with a title that is playing or in a playlist, and into a dance that has no folder yet.
- Long evening run: battery, heat, memory with Rubber Band active for hours.
- Ultimate Ears special functions: not built, so not tested; playback over UE speakers as normal Bluetooth speakers works.
- BPM accuracy across the whole library (the user chose to leave detection as it is, 2026-12-12).
