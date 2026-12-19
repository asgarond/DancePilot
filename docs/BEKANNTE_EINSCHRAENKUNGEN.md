# Known limits

Status 2026-12-12.

## Android and manufacturers

- **Connecting a paired speaker:** Android gives apps no supported way to connect an already paired Bluetooth speaker
  (the A2DP `connect` call is hidden API). The speaker window pairs new speakers itself and opens the system Bluetooth
  settings for paired ones.
- **Ultimate Ears:** UE speakers play like any Bluetooth speaker and count as external output (blue speaker symbol).
  Their special functions (PartyUp/XUp, volume and battery over the UE protocol, power off) are **not** built in. The
  analysis in [UE_APK_ANALYSE.md](UE_APK_ANALYSE.md) found the protocol in the UE app, but it is not confirmed on
  hardware for all models; the official UE app remains the way to use them.
- **Settings transfer by Bluetooth:** the receiving device must have DancePilot open in the foreground (it only
  announces itself while open) and Bluetooth on. Some devices cannot advertise Bluetooth LE at all; they can still send,
  and the file route works everywhere. On Android 11 and older the search needs the location permission.
- **Storage:** the music folder is accessed through the Storage Access Framework. If the SD card is swapped or the
  permission is withdrawn, the folder has to be chosen again (the settings show it in orange).
- **Battery savers:** some manufacturers stop background services hard. The queue is saved every 5 s while playing, so
  at most a few seconds are lost; playback itself runs in a foreground service.

## App

- **Tempo:** the tempo window allows 70–130 % of the original tempo. Rubber Band costs more CPU than Sonic; with the
  tempo at the original speed the stage is bypassed.
- **BPM detection** can miss on titles with a weak beat or an unusual tempo for their dance; the range of the dance
  decides between half and double tempo. A `TBPM` tag between 40 and 260 always wins over the measurement. The user
  chose to leave detection as it is (2026-12-12).
- **Tags are only read**, except when "Zuordnung ändern" moves a title or a newly chosen folder is tidied: then the genre
  is written, and title and artist where the file has none. Favourites and tempos
  live in the app's database and are lost when the app is uninstalled, unless exported first ("Als Datei speichern").
  By decision (2026-12-12) the saved tempo is not written to `TBPM`.
- **"Zuordnung ändern" needs write access** to the music folder (granted when the folder is chosen). On another device
  with its own copy of the music, the file there keeps its old dance until it is changed there too; the settings
  transfer then reports such titles as "not found", because the dance is part of the match.
- **Matching titles between devices** uses dance, title and artist. Titles with different tags on the two devices are
  reported as "not found"; two files with the same dance, title and artist get the same settings.
- **Cover** is only shown in the tablet layout and only if the file has an embedded picture.
- **Genre, file name or folder decides the dance:** titles where none of them names a known dance are not listed (the
  settings count them). A name without a dance is read as "Artist - Title"; the other way round swaps the two.

## Licence

The Rubber Band Library is GPL v2+. The user decided (2026-12-12) to give the app away free under the GPL v3 or later
(see [LICENSE](../LICENSE)); whoever receives the app must also be able to get the source code. No commercial Rubber
Band licence is needed for that. Selling the app with closed source would need one.
