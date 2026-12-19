# BPM and tags

Status 2026-12-12.

## Which tags are read

| Field | MP3 (own reader, `Id3Reader`) | OGG, FLAC, WAV, M4A (jaudiotagger) | Use |
|---|---|---|---|
| Title | `TIT2` | title | list, player |
| Artist | `TPE1` | artist | list, player |
| Album | `TALB` | album | stored only |
| Genre | `TCON` | genre | **decides the dance** |
| BPM | `TBPM` | BPM | original tempo |
| Cover | `APIC` | artwork | tablet player (read with `MediaMetadataRetriever`) |

Files without a tag keep their file name as the title.

## Dance from the genre tag

`DanceType.fromGenre` splits the genre value at NUL, `;` and `/`, normalises each part (lower case, `-` and `_` to space,
spaces collapsed) and takes the first part that matches an alias:

| Code | Dance | Aliases | Tempo range (BPM) |
|---|---|---|---|
| SWZ | Slow Waltz | slow waltz, english waltz, langsamer walzer | 75–100 |
| TGO | Tango | tango | 108–145 |
| VWZ | Viennese Waltz | viennese waltz, wiener walzer, **walzer** | 150–195 |
| SLF | Slow Foxtrot | slowfox, slow fox, slow foxtrot, slow foxtrott | 100–132 |
| QST | Quickstep | quickstep, quick step | 180–220 |
| PAD | Paso Doble | paso doble, pasodoble, paso | 105–135 |
| SBA | Samba | samba | 88–115 |
| CHA | Cha-Cha-Cha | cha cha, cha cha cha, chacha, chachacha | 105–140 |
| RBA | Rumba | rumba | 85–120 |
| JVE | Jive | jive | 145–190 |
| MBO | Mambo | mambo | 160–215 |
| BCT | Bachata | bachata | 105–150 |

A plain "Walzer" means Viennese Waltz (the user's decision, 2026-11-22). Paso Doble sits in the Standard column at the
user's wish. Titles whose dance is not recognised are counted in the settings and left out of the lists.

If the genre names no dance, `DanceFinder` looks at the file name up to the first " - " (a leading track number is
skipped) and then at the folder names, the nearest first. Both accept the aliases above and the codes. A dance word
elsewhere in the name does not count ("Mambo No. 5").

## Tidying a newly chosen folder

`FolderOrganizer` runs only after "Musikordner auswählen" and only after a confirmation. It creates the missing ones of
the twelve dance folders (beside existing ones), and moves, renames and tags every recognised title that does not follow
"<dance folder>/Dance - Title - Artist" yet (`Filing`). Title and artist come from the tags, gaps from the file name; a
genre like "Pop" is replaced by the dance. `TrackMover` writes the new file completely and checks its size before the old
one is deleted. "Titel hinzufügen" creates missing dance folders too, and saves all recognised titles with one tap.

## Original tempo

1. The `TBPM` value, if it lies between 40 and 260.
2. Otherwise the tempo measured by the app (`bpmBase`), stored in the database after the first play, or when the
   tempo window is opened from the title list.

**Measurement** (`TempoDetector`): the title is decoded once (together with the waveform). Every 10 ms the energy of the
bass (low pass at about 150 Hz) and of the rest is noted; rises of that energy mark note onsets. The autocorrelation of
the onsets is scored for every tempo in the dance's range, counting several beats (harmonics), and the best one wins.
Each range spans less than a factor of two, so half and double tempo cannot be confused. If a title is shorter than
8 s or has no clear beat, there is no value and the tempo window says so.

## Changing and saving the tempo

- The tempo window opens from the player (current title) or with "+/−" next to the star in the title list of a dance
  (any title; "Anhören" plays it at the chosen tempo).
- It steps in 1 BPM, limited to 70–130 % of the original tempo.
- The change is heard at once: `playSpeed = wanted / original`, applied by Rubber Band (R3 engine) with the pitch
  unchanged. The player as a whole accepts 0.5–2.0.
- "Speichern" stores `bpmSaved` in the database. From then on the title always plays at that tempo, in every mode.
  Closing without saving goes back to the saved tempo.
- Rubber Band replaced Media3's Sonic in December 2026: at 190 → 180 BPM Sonic and a WSOLA attempt produced audible
  artefacts, R3 sounded clean in the listening test.

## What is written to files

- **Existing files in the music folder are changed only by "Zuordnung ändern".** Favourites, measured and saved tempos
  live in the database only; the transfer to another device carries favourites and saved tempos, the other device
  measures on its own (see [ARCHITEKTUR.md](ARCHITEKTUR.md)).
- **"Zuordnung ändern"** (settings) files a title under another dance, after a confirmation: `TrackReassigner` copies
  the file, rewrites the genre and fills a missing title or artist (`TagFile.writeDance`, with the word the library uses for the new dance),
  writes it into that dance's folder (the same lookup as "Titel hinzufügen"; a name in the scheme
  `Dance - Title - Artist.ext` gets the new dance word, other names stay), updates the database row in place (same id,
  so favourite, saved tempo and playlists stay) and only then deletes the old file. If the delete fails, the app says
  the old file is still there. A measured tempo outside the new dance's range is measured again. The audio data stays
  bit-identical; jaudiotagger may reorder the tag frames.
- **"Titel hinzufügen"** works on a copy of the picked file: it writes title, artist, album ("Tanzmusik") and genre
  (the word the library already uses for that dance, e.g. "Walzer") with jaudiotagger, then creates
  `Dance - Title - Artist.ext` in the folder of that dance (or a new folder named after it). The original stays
  untouched; other tags of the copy stay as they were.
- The saved tempo is not written into `TBPM`, by the user's decision (2026-12-12): the music files stay as they are.
