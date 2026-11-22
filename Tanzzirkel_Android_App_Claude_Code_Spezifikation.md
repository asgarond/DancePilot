# Tanzzirkel – Android-Musikplayer für Tanzabende
## Implementierungsauftrag und technische Spezifikation für Claude Code

**Dokumentversion:** 1.0  
**Stand:** 22. November 2026  
**Sprache der App:** Deutsch  
**Priorität:** Funktionsfähige, zuverlässige Offline-Android-App mit intuitiver Bedienung auf Tablet und Smartphone.

---

## 0. Dein Arbeitsauftrag (an Claude Code)

Du bist leitender Android-Entwickler, Audio-DSP-Entwickler und Bluetooth-Protokollanalyst. Erstelle aus diesem Dokument eine **installierbare, tatsächlich funktionierende Android-App** einschließlich Quellcode, Build-Konfiguration, Tests und Dokumentation.

1. **Untersuche zuerst das Hauptverzeichnis des vorhandenen Projekts**, insbesondere sämtliche dort befindlichen Android-Anwendungspakete (`.apk`, `.apks`, `.apkm`, `.xapk`, `.apkx`) sowie bereits vorhandenen Quellcode, Konfigurationsdateien und Bibliotheken. Die APKs sind Referenzmaterial für die Analyse der Ultimate-Ears-Funktionen; behandle sie **nicht** als bereits geprüfte oder funktionsfähige Schnittstellen.
2. Analysiere die enthaltene(n) **Ultimate-Ears-App(s)** technisch und dokumentiere nachvollziehbar, welche Lautsprechermodelle, Bluetooth-Profile, BLE/GATT-Kommandos, Gruppierungsfunktionen und sonstigen Features anhand des Materials wirklich nachgewiesen sind. Prüfe auch, ob weitere APKs für die Aufgabenstellung relevant sind.
3. Implementiere zunächst einen **vollständig funktionsfähigen Musikplayer** mit drei Modi, Bibliothek, Favoriten, BPM-Anzeige, Live-Tempoänderung, Waveform und Registerspeicherung. Eine nicht verstandene UE-Protokollfunktion darf den Musikplayer nicht blockieren.
4. Implementiere Bluetooth-Auswahl und das tatsächlich belegte Maß an Ultimate-Ears-Integration. **Keine erfundenen BLE-UUIDs, Kommandos oder Versprechen**. Nicht belegte Funktionen sind offen als solche zu dokumentieren; es muss eine brauchbare Fallback-Bedienung über Android bzw. die offizielle UE-App geben.
5. Kompiliere nach relevanten Arbeitsschritten, behebe Fehler und führe die verfügbaren Tests durch. Liefere Debug-APK, vollständigen Projektordner, README und Analysebericht. Wo echte Bluetooth-Lautsprecher fehlen, dokumentiere die Hardwaretests als ausstehend und behaupte keine erfolgreiche Praxisprüfung.
6. Schreibe alle wesentlichen Ergebnisse in Markdown-Dateien im Projekt. Erstelle keine bloße Demonstrationsoberfläche mit Fake-Funktionen. Verwende sinnvolle Defaultwerte, falls Details offen sind; mache solche Entscheidungen konfigurierbar.

**Wichtig:** Die APKs befinden sich laut Auftraggeber im **lokalen Projekt-Hauptverzeichnis**. Sie wurden diesem Chat nicht als zugängliche Dateien übergeben. Die konkrete Analyse der APK-Inhalte ist deshalb **Aufgabe der lokalen Claude-Code-Ausführung** und hier nicht vorweggenommen.

---

## 1. Ziel und Einsatzszenario

Die Anwendung wird beim Tanzzirkel während Tanzabenden betrieben. Eine lokale Musiksammlung enthält MP3-Dateien; die Information über die Tanzart (z. B. Rumba, Walzer, Jive) ist bereits in den **MP3-Metadaten (ID3-Tags)** hinterlegt. Bedienende sollen ohne lange Suche schnell Musik zum gewünschten Tanz finden, vorab anhören, als Favorit kennzeichnen, Tanzfolgen oder konkrete Liedlisten speichern und die Wiedergabe auf einem ausgewählten Bluetooth-/Ultimate-Ears-Lautsprecher hören können.

Die App muss vollständig **offline** benutzbar sein. Die Hauptbedienung erfolgt per Touch, auch auf größeren Android-Tablets; Hoch- und Querformat sowie Smartphone-Displays sind zu berücksichtigen. Große, deutlich lesbare Bedienelemente sind für die Arbeit in einem Tanzsaal vorzusehen.

**Leitprinzip:**
- **Tanzfolge (Sequenz):** Liste aus *Tanzarten*; beim Start wird pro Tanzart ein passender **favorisierter** Titel zufällig ausgewählt.
- **Playlist:** Liste aus *konkreten Musikdateien*, deren Reihenfolge für spätere Wiedergabe erhalten bleibt.
- **Sofort Tanzen:** spontane, noch nicht dauerhaft gespeicherte Tanzfolge aus Symbolen, ebenfalls mit zufälliger Favoritenauswahl.

Diese drei Konzepte dürfen in der Datenstruktur und Benutzeroberfläche nicht verwechselt werden.

## 2. Tanzkategorien und Kürzel

Die rechts angeordneten Tanzsymbole tragen **genau** die folgenden, jeweils drei Zeichen langen Kürzel:

| Kürzel | Tanzart (deutsche Anzeige) | Erkennung üblicher alternativer Tag-Werte |
|---|---|---|
| `BCT` | Bachata | Bachata |
| `CHA` | Cha-Cha-Cha | Cha Cha, Cha-Cha, Cha-Cha-Cha |
| `JVE` | Jive | Jive |
| `MBO` | Mambo | Mambo |
| `QST` | Quickstep | Quickstep, Quick Step |
| `RBA` | Rumba | Rumba |
| `SBA` | Samba | Samba |
| `SLF` | Slowfox | Slowfox, Slow Foxtrot, Slow Foxtrott |
| `SWZ` | Langsamer Walzer | Slow Waltz, English Waltz, Langsamer Walzer, Waltz* |
| `TGO` | Tango | Tango |
| `VWZ` | Wiener Walzer | Viennese Waltz, Wiener Walzer |

`*` Die alleinige Bezeichnung „Waltz“ ist mehrdeutig. Bei widersprüchlichen oder uneindeutigen Tags nicht automatisch falsch zuordnen, sondern die Kategorie zur Bestätigung anbieten.

- Kategorien im Code als Enum/konstante, stabile IDs modellieren. Anzeigenamen und Tag-Aliasse getrennt halten.
- Die Tabelle ist ein **Default-Mapping**, kein Beweis über die tatsächliche Tag-Struktur. Beim ersten Import müssen Beispieldateien gelesen werden: mögliche Quellen sind insbesondere `TCON` (Genre), `COMM` (Kommentar), passende `TXXX`-Felder (beispielsweise `DANCE`, `TANZ`, `STYLE`) oder ein anderes Feld.
- In den Einstellungen muss auswählbar sein, **welches Feld** die Tanzkategorie liefert; bei Bedarf mehrere Felder mit geordneter Priorität. Auf Wunsch je Titel manuell korrigierbar.
- Nicht eindeutig identifizierbare Titel in „Ohne Tanzzuordnung“ sammeln; nicht verwerfen.
- Ein Song gehört normalerweise zu einer Tanzkategorie. Falls mehrere Tags konkurrieren, Konflikt sichtbar machen und manuell entscheiden lassen.

## 3. Musiksammlung, Quellverzeichnis und Metadaten

### 3.1 Quellpfad

Im Einstellungsbereich: **„Musikordner auswählen“** mit sichtbarer Anzeige des ausgewählten Quellpfads/Verzeichnisnamens und Status der Zugriffsrechte.

- Ordnerauswahl über Android **Storage Access Framework (SAF) / ACTION_OPEN_DOCUMENT_TREE**. `content://`-URIs und die persistente Zugriffsberechtigung verwenden (`takePersistableUriPermission`).
- Der ausgewählte Ordner kann im internen Speicher oder auf einer SD-Karte liegen. **Unterordner rekursiv** durchsuchen.
- Android lässt nicht jeden frei eingegebenen Dateisystempfad zu. Ein manuell eingetragener Pfad ist höchstens Komfortfunktion; erforderliche Berechtigungen müssen über die Android-Dateiauswahl bestätigt werden. Keine Umgehung durch `MANAGE_EXTERNAL_STORAGE` als Standardansatz.
- Bevorzugt MP3 (`audio/mpeg`, `.mp3`). Andere Formate als später optionale Erweiterung behandeln; notwendige MP3-Tag-Schreibfunktion hat Vorrang.
- Schaltflächen: **Ordner auswählen**, **Bibliothek einlesen**, **Aktualisieren**, optional **Fehler anzeigen**.
- Nach Import Anzahl der Dateien, pro Tanz die Anzahl der gefundenen Titel und Favoriten, unbekannte Titel, Fehlerfälle und laufenden Fortschritt anzeigen.

### 3.2 Import und Synchronisierung

- Laufende UI nicht blockieren; Scan und Metadatenanalyse auf Background-Threads/WorkManager nach passendem Ausführungsmodell.
- Auslesen: Titel (`TIT2`), Interpret (`TPE1`), Album, Dauer, Tanzkategorie, vorhandene BPM (`TBPM`), Dateiname, URI, ggf. Cover, sample rate/Kanalzahl.
- Stabile Track-ID in lokaler Datenbank, zusammen mit URI/Document-ID, Größen-/Änderungsinformationen und Metadaten. Bei geänderten Tags oder erneutem Scan **Favoriten, BPM-Offsets und gespeicherte Playlists erhalten**.
- Dateiumbenennung/Dateiverschiebung erkennen, soweit möglich; wenn ein Song nicht mehr erreichbar ist, gespeicherte Listen nicht stillschweigend zerstören, sondern ihn als „Datei fehlt“ markieren.
- Doppelte Dateien anhand einer nachvollziehbaren Heuristik behandeln, nicht bloß anhand gleichen Songtitels zusammenwerfen.
- Titellisten sortierbar nach Titel, Interpret, BPM, Länge; Suche nach Text; Filter Favoriten.

### 3.3 Tag-Schreibzugriff und Datensicherheit

Die App soll BPM nach Berechnung in die MP3-Tags schreiben und dem **Titel im Tag** die BPM anhängen, **ohne den Dateinamen zu verändern**.

- Original-BPM der Aufnahme in den standardisierten ID3v2-Frame **`TBPM`** schreiben.
- Beispiel: Ursprünglicher `TIT2` = `Besame Mucho`; nach Ermittlung von 120 BPM: `Besame Mucho (120 BPM)`.
- Eine bereits vorhandene BPM-Angabe am Ende erkennen und **ersetzen**, nicht mehrfach anhängen (`… (120 BPM) (120 BPM)` darf nicht entstehen).
- Originaltitel intern sichern, z. B. in der Datenbank und, sofern sinnvoll und kompatibel, in einem eigenständig benannten `TXXX`-Frame.
- Datenbank ist der unmittelbare zuverlässige Speicher für App-Zustände. Die **Datei selbst darf ausschließlich bei tatsächlicher Schreibberechtigung verändert** werden. Bei fehlender Berechtigung: Status „BPM nur in App gespeichert / Tag-Schreiben ausstehend“.
- Beim erstmaligen aktiven Dateischreiben einen Hinweis geben, dass bestehende MP3-Metadaten verändert werden. Schreibmodus in Einstellungen änderbar (standardmäßig nach Benutzerfreigabe aktiv).
- ID3v2.3/v2.4, Umlaute/Unicode, eingebettete Cover und unbekannte Frames erhalten. Keine Neukodierung der MP3-Audioframes.
- Tag-Schreibzugriff möglichst sicher/atomar durchführen: temporäre Datei/Backup, verifizieren, erst dann Original ersetzen, sofern Dokumentprovider dies erlaubt. Ist eine sichere Änderung nicht möglich, **nicht** riskant überschreiben, sondern Datenbank-Fallback anbieten.
- Während der Wiedergabe laufende Datei nicht unkontrolliert umschreiben. Schreibvorgänge nach Möglichkeit in einer sicheren Pause oder nach Titelende einplanen.

## 4. Benutzeroberfläche und Navigation

### 4.1 Grundstruktur

Die App hat drei Hauptregister/Modi:

1. **Sofort Tanzen**
2. **Vorgefertigte Sequenz**
3. **Playlist**

Eine dauerhaft erreichbare **Player-Zone** informiert über die aktuelle Wiedergabe. Oben: App-Name, Quellordner-Status, Lautsprecherbutton 🔊 mit aktuellem Ausgabegerät, Einstellungsbutton. Die Hauptfläche wird im Querformat bevorzugt zweigeteilt:

```text
┌──────────────────────────────────────────────────────────────────────────┐
│ TANZZIRKEL          [Sofort Tanzen] [Sequenz] [Playlist]       [🔊] [⚙] │
├───────────────────────────────────────────────┬──────────────────────────┤
│                                               │ TANZSYMBOLE              │
│  LISTE / SPIELFOLGE / MUSIKTITEL              │ [BCT] [CHA] [JVE]        │
│                                               │ [MBO] [QST] [RBA]        │
│  Einträge, Auswahl, Sortieren, Verschieben    │ [SBA] [SLF] [SWZ]        │
│                                               │ [TGO] [VWZ]              │
│                                               │                          │
│  [Anhören] [Favorit] [Hinzufügen] [Speichern]  │                          │
├───────────────────────────────────────────────┴──────────────────────────┤
│ JETZT: Titel – Interpret                    BPM: 120  [-] [+] [Speichern] │
│ 01:14   [L-Kanal-Waveform + R-Kanal-Waveform mit Fortschrittslinie]  -02:38│
│ [⏮] [▶/⏸] [⏹] [⏭]   [Durchlauf: AN/AUS]    Lautstärke / Ausgabegerät       │
│ DANACH: Titel – Interpret                                        03:28  │
└──────────────────────────────────────────────────────────────────────────┘
```

Diese Zeichnung ist **ein funktionales Layoutbeispiel**, kein starres Pixelraster. Auf schmalen Displays den Symbolbereich aufklappbar bzw. unter die Liste setzen, Player-Zone kompakt/aufklappbar gestalten; alle Funktionen müssen erreichbar bleiben.

### 4.2 Bedienprinzipien

- Große Tanzkacheln mit klar erkennbarem Kürzel; optionale Unterscheidung per Farbe und ausgeschriebenem Namen, aber **nicht allein durch Farbe**.
- Drag & Drop als primärer Weg, eine Tanzkachel zur Sofortfolge bzw. Sequenz hinzuzufügen. Zusätzlich **Antippen/Plus-Button** als barrierearme Alternative zum Ziehen.
- In Listen müssen Einträge per Touch umsortiert und entfernt werden können (Löschen mit Undo oder Bestätigung).
- Auswahl eines Titels visuell eindeutig; zwischen „markiert“ und „wird gerade abgespielt“ unterscheiden.
- App-Stil: ruhiger, kontrastreicher dunkler Modus für Tanzsäle, große Schrift, ausreichend große Touch-Ziele, anpassbar an verschiedene Bildschirmgrößen.
- Bei Verbindungsausfall, leerem Favoritenpool und fehlenden Dateien konkrete deutschsprachige Fehlermeldungen.
- **Keine** Play-Buttons, Bluetooth-Buttons, Menüs oder Listen ohne echte hinterlegte Aktion.

## 5. Wiedergabemodus A: „Sofort Tanzen“

### 5.1 Erstellung

Der rechte Bereich enthält alle elf Tanzsymbole. Ein Symbol wird auf eine linke, zunächst leere **Sofort-Spielreihenfolge** gezogen oder alternativ angetippt. Jedes Element repräsentiert eine Tanzart, nicht einen bestimmten Track.

Beispiel:

```text
[JVE] → [CHA] → [RBA] → [SWZ]
```

Beim Hinzufügen bzw. spätestens beim Beginn der Wiedergabe wird **für jede Tanzkachel zufällig genau ein Titel gewählt**, der
1. zur Kategorie gehört,
2. in der Musikbibliothek erreichbar ist und
3. vorher als **Favorit** markiert wurde.

Die konkrete Auswahl wird spätestens zu Wiedergabebeginn eingefroren und für „Jetzt“ sowie „Danach“ angezeigt. Ein neuer Start der Sofortfolge darf erneut zufällig ziehen; eine wiederholbare Wahl ist in der laufenden Queue stabil.

- Nach Möglichkeit dieselbe Datei nicht zweimal innerhalb eines Durchgangs auswählen, solange genügend verschiedene Favoriten existieren.
- Bei nur einem geeigneten Favoriten ist Wiederholung erlaubt.
- Bei null Favoriten für eine Kategorie Fehlermeldung „Keine Favoriten für [Tanz]“ mit direktem Weg zur zugehörigen Titelliste; den Eintrag nicht kommentarlos ignorieren.
- Reihenfolge der Tanzkacheln durch Ziehen ändern, Kacheln entfernen und weitere hinzufügen.

### 5.2 Automatischer Durchlauf

Schaltfläche **„Durchlauf“** mit Zuständen **AN/AUS** (Default **AN**):

- **AN:** Nach jedem Titel beginnt automatisch der nächste gewählte Titel der Spielreihenfolge. Nach dem letzten Titel stoppt die Wiedergabe.
- **AUS:** Nach dem Ende des jeweiligen Titels stoppt/pausiert die App. Die nächste Queue-Position bleibt vorbereitet und startet erst durch ausdrücklichen Druck auf Play/Weiter. Damit das Verhalten eindeutig bleibt, darf sie nicht automatisch übersprungen werden.
- Der Modus muss leicht erreichbar sein. Einstellung möglichst auch in den anderen Wiedergabemodi nutzbar, aber **Default bleibt AN**.
- Kein ungewollter Loop der gesamten Queue; ein separat aktivierbarer Endlosmodus wäre spätere Erweiterung.

## 6. Wiedergabemodus B: „Vorgefertigte Sequenz“

Es stehen **exakt fünf Speicherregister** für vorgefertigte **Tanzabfolgen** zur Verfügung, sichtbar z. B. als `1` bis `5` mit optional frei vergebenen Namen („Standardrunde“, „Lateinrunde“ usw.).

- Gewähltes Register laden, bestehende Tanzkacheln in ihrer Reihenfolge zeigen.
- Rechts Tanzsymbole in die Sequenz ziehen/tippen, links umordnen und entfernen.
- **Speichern** persistiert die Reihenfolge der **Tanzarten** samt Registernamen, nicht bereits ausgewählte zufällige MP3-Dateien.
- Start erzeugt für jede Tanzart eine konkrete, zufällige Auswahl aus den zugeordneten **Favoriten** nach den Regeln von „Sofort Tanzen“.
- Weitere Starts derselben gespeicherten Sequenz dürfen andere favorisierte Titel wählen.
- Leere Register als „Noch nicht belegt“ anzeigen; Überschreiben bestehender Register nur kontrolliert.
- Der Zustand der fünf Register muss App-Neustarts überstehen.

Beispiel Register 2 „Standard“:

```text
SLF → TGO → VWZ → SWZ → QST → CHA → SBA → RBA → JVE
```

## 7. Wiedergabemodus C: „Playlist“

Es stehen **exakt fünf weitere, von Sequenzregistern getrennte Register** für dauerhaft gespeicherte **Playlists aus konkret ausgewählten Musiktiteln** zur Verfügung.

### 7.1 Playlist zusammenstellen

1. Benutzer wählt ein Playlist-Register (1–5, optional Name).
2. Antippen eines Tanzsymbols rechts **filtert die linke Bibliotheksliste** auf die zugehörige Tanzart. Alle passenden Musiktitel untereinander anzeigen.
3. In jedem Eintrag mindestens Titel, Interpret, Dauer, erkannte BPM, Favoritenstatus und optional Verfügbarkeit zeigen.
4. Benutzer tippt einen Titel an. Am unteren Rand der **Titelliste** stehen die vier geforderten Buttons:
   - **„Anhören“:** Startet eine Vorhörwiedergabe des markierten Titels; zeigt Player-Zone und Stereo-Waveform; fügt ihn nicht automatisch der Playlist hinzu.
   - **„Favorit“:** Markierten Titel als Favorit markieren/Markierung entfernen. Sichtbaren Sternstatus unmittelbar aktualisieren.
   - **„Hinzufügen“:** Hängt genau den ausgewählten konkreten Titel an das Ende des aktuell bearbeiteten Playlist-Registers an.
   - **„Liste speichern“:** Persistiert die aktuell zusammengestellte Titelliste im gewählten Register.
5. Die Playlist kann Einträge nachträglich verschieben/entfernen; Änderungen sind erkennbar noch nicht gespeichert, bis „Liste speichern“ betätigt wurde (alternativ explizite sichere Autosave-Regel dokumentieren).
6. Start einer Playlist spielt **genau diese Dateien in der gespeicherten Reihenfolge**, ohne erneute zufällige Musikauswahl.

**Wichtig:** Vorhören darf die gerade aktive Haupt-Queue nicht versehentlich überschreiben. Geeignete UX wählen: pausieren und später fortsetzen oder bewusst in eine separate Vorschau wechseln, mit eindeutiger „Zur Hauptwiedergabe zurück“-Aktion; niemals zwei konkurrierende Audioausgaben gleichzeitig erzeugen.

### 7.2 Persistenz

- Fünf Slots; Namen veränderbar.
- Eine Playlist referenziert stabile Track-IDs und die Reihenfolge.
- Favoriten sind **global pro Track**, nicht je Playlist.
- Fehlende Tracks sichtbar markieren; Listen auch dann öffnen und bearbeiten können.
- Geeignete sichtbare Abgrenzung zwischen **Bibliotheksfilter** (linke Trefferliste) und **aktuellem Playlist-Inhalt** schaffen; am Tablet etwa Untertab oder zwei getrennte Listenbereiche innerhalb der linken Spalte.

## 8. Player-Zone und Stereo-Waveform

### 8.1 Laufender Titel

Anzeigen:
- Titel, Interpret, Tanzkürzel, ursprüngliche BPM und bei aktiver Änderung wirksame BPM.
- **Links oberhalb der Waveform:** bereits abgelaufene Spielzeit `mm:ss`.
- **Rechts oberhalb der Waveform:** noch verbleibende Spielzeit `-mm:ss`, bezogen auf die reale Wiedergabegeschwindigkeit.
- **Über die gesamte Länge des Titels:** Stereo-Amplitudenverlauf als **zwei getrennte Waveforms** (oben L, unten R), deutlich sichtbare laufende Positionsmarke und Fortschrittsfärbung.
- Start, Pause, Stopp, voriger/nächster Titel, optional Seek durch Tippen/Schieben in der Waveform; Audiofokus und Bluetooth-Verbindungsverlust berücksichtigen.

Die Waveform zeigt **den gesamten Titel gleichzeitig**, nicht nur Sekunden um die aktuelle Abspielposition. Es ist ausdrücklich eine zeitbasierte **Stereo-Wellenform**, kein Spectrum Analyzer und keine dekorativ animierten Balken.

### 8.2 Nächster Titel

Direkt darunter kleinerer Bereich:

`DANACH: [Titel] – [Interpret] | [mm:ss]`

- Keine Waveform für diesen Titel anzeigen.
- Bei Stop-nach-jedem-Lied trotzdem korrekt vorbereiteten Nachfolger anzeigen.
- Bei der letzten Position „Kein weiterer Titel“.

### 8.3 Technische Umsetzung der Wellenform

- Datei bei erstmaliger Aufnahme in Bibliothek bzw. im Hintergrund **dekodieren und für beide Kanäle Peaks oder RMS/Peak-Buckets über die gesamte Laufzeit berechnen**, bei Bedarf kombinieren.
- Für Stereo-Kanäle getrennte Werte speichern. Bei Mono entsprechend kennzeichnen bzw. identische Kurve darstellen.
- Caching (z. B. einige tausend Min-/Max-Werte pro Kanal) in der lokalen Datenbank oder als Cache-Datei pro Track; bei Dateimodifikation ungültig machen.
- Kein vollständiges PCM großer MP3-Dateien dauerhaft im RAM halten; Sampling/Dekodierung in einem Worker und Downsampling in Buckets.
- Waveform auch bei noch laufender Analyse durch Fortschrittsanzeige/Platzhalter ersetzen, ohne Wiedergabe zu behindern.
- Laufende Position aus dem Player-Zustand und geänderter Geschwindigkeit ermitteln, nicht mit einem entkoppelten UI-Timer erfinden.

## 9. BPM-Ermittlung, Tempoänderung und Speichern

### 9.1 BPM-Erkennung

- Existierendes `TBPM` zunächst übernehmen, sofern plausibel und nicht offensichtlich defekt.
- Fehlt BPM, soll die App die Geschwindigkeit **automatisch aus den Audiodaten bestimmen** (Onset-/Beat-Tracking/Tempoanalyse), vorzugsweise offline im Hintergrund. Qualität, Lizenz, Android-Kompatibilität und Rechenlast der ausgewählten DSP-Lösung dokumentieren.
- BPM-Analyse darf UI und aktive Musikwiedergabe nicht stören. Ergebnisse cachen.
- Häufige BPM-Mehrdeutigkeit beachten: 60/120, 90/180 sowie 3/4- und 6/8-Metrik (insbesondere Walzer). Kandidaten, Konfidenz und **manuelle Korrektur der Original-BPM** vorsehen.
- Die Tanzkategorie darf für eine Plausibilitätskontrolle und zur Auflösung von Halb-/Doppeltempo helfen, muss aber unabhängig vom Erkennungsergebnis bestehen bleiben. Nicht stur auf einen Standard-BPM-Wert normalisieren.
- Sehr kurze, rhythmisch schwache oder wechselnde Stücke mit „BPM unsicher“ kennzeichnen. Benutzer kann Wert festlegen.
- ID3-Daten für ermittelte/verifizierte Original-BPM gemäß Abschnitt 3.3 aktualisieren.

### 9.2 Live-Tempo mit drei Buttons

Neben der Anzeige für den **gerade laufenden Song** exakt diese drei Schaltflächen anbieten:

- **`+`**: effektive Wiedergabegeschwindigkeit **um exakt +1 BPM** erhöhen.
- **`−`**: effektive Wiedergabegeschwindigkeit **um exakt −1 BPM** verringern.
- **`Speichern`**: erprobte Geschwindigkeit als **individuellen Offset für diesen Track** für künftiges Abspielen sichern.

Die Änderung ist **sofort hörbar**, ohne Wiedergabe von vorne zu beginnen; die **Tonhöhe bleibt möglichst konstant** (Time-Stretching / pitch-preserving). Verwende dafür Media3/ExoPlayer PlaybackParameters (Speed/Pitch) oder eine nachweislich geeignete DSP-Lösung und teste Klangqualität, Pausen und Bluetooth-Ausgabe.

Mathematische Definition:

```text
BPM_original = in der Datei vorhandenes/ermitteltes Tempo
Offset_BPM   = vom Anwender gespeicherte Differenz in BPM
BPM_ziel     = BPM_original + Offset_BPM
SpeedFactor  = BPM_ziel / BPM_original
PitchFactor  = 1.0
```

Beispiel:

```text
Original:           120 BPM
Während des Hörens:  +  +  +  => 123 BPM
Wiedergabefaktor:  123 / 120 = 1,025
„Speichern“:       Offset = +3 BPM
Nächste Wiedergabe: 123 BPM mit Faktor 1,025, ohne Audio-Datei neu zu kodieren.
```

- Der gespeicherte Offset wird beim nächsten Start **automatisch** angewandt.
- Startet ein Song mit gespeichertem Offset, muss die BPM-Anzeige die reale Zielgeschwindigkeit zeigen; zusätzliche `+`/`−` wirken darauf.
- Ohne Betätigung von „Speichern“ bleibt die Änderung temporär. Wechsel zu anderem Titel darf ungespeicherte Änderungen verwerfen; Benutzerhinweis optional.
- Ein gesondertes „Zurück auf Originaltempo“ ist sinnvoll (etwa langer Druck / Kontextmenü), ohne die drei Kernbuttons zu ersetzen.
- Sinnvolle technische Grenzen gegen unzulässige Speed-Faktoren, mit verständlichem Hinweis bei Erreichen der Grenze; Limits konfigurierbar.
- Der Offset gehört primär in die **App-Datenbank**, optional zusätzlich in **einen ausdrücklich als App-spezifisch benannten `TXXX`-Frame** (z. B. `TXXX:TANZZIRKEL_BPM_OFFSET`).
- **Wichtig:** `TBPM` bleibt der Wert der **Originalaufnahme**, selbst wenn die App die Musik beschleunigt. Der Original-BPM-Anhang in `TIT2` ändert sich bei reinem Live-Tempooffset **nicht**. In der App ist der Zielwert separat erkennbar, z. B. `120 → 123 BPM`.
- Falls Original-BPM manuell korrigiert wird, Speed-Faktor und Offset nachvollziehbar neu berechnen bzw. den Nutzer informieren; keine mathematische Inkonsistenz.

## 10. Audioausgabe: Lautsprechersymbol und Bluetooth

### 10.1 Oberfläche

In der oberen App-Leiste permanenter Button mit **Lautsprechersymbol `🔊`**. Beim Öffnen Auswahl:

- **„Bluetooth“** – Standard-Audiogeräte.
- **„Ultimate Ears“** – UE-Geräte und, soweit technisch nachgewiesen, besondere UE-Gruppenfunktionen.

Immer den aktuellen System-Ausgabeweg (Handylautsprecher/verbundenes Bluetooth-Gerät) und tatsächlichen Verbindungsstatus anzeigen, nicht lediglich „Gerät gesehen“ als „verbunden“ deklarieren.

### 10.2 Standard-Bluetooth

Beim Öffnen **zuerst bereits bekannte/gekoppelte Geräte** anzeigen, nach Möglichkeit mit Hinweis, ob aktuell verbunden und für Audio geeignet. Bekannte Geräte dürfen bei passendem Systemzustand direkt zur Wahl gestellt werden.

Darunter **„Alle sichtbaren Lautsprecher suchen“**:
- Startet aktive Suche nach auffindbaren Bluetooth-Geräten (Classic Discovery und, falls sinnvoll, BLE Scan). Benutzer kann abbrechen/neu suchen.
- Audio-Geräte nach Geräteklasse/Profil/Name filtern oder als mögliche Lautsprecher markieren; unsichere Ergebnisse als „Gerätetyp unbestätigt“ kennzeichnen.
- Neue Geräte dürfen zur Android-Pairing-UI geführt werden. Vorhandene Geräte auf den System-Audio-Ausgabedialog / Medien-Ausgabewähler leiten, wenn Android keine direkte öffentliche Routing-API anbietet.
- Nach erfolgter System-Verbindung Status und aktives Ausgabegerät aktualisieren; keine falsche Erfolgsmeldung.
- Erforderliche Berechtigungen inkl. Android-12+-`BLUETOOTH_SCAN` und `BLUETOOTH_CONNECT` zur Laufzeit abfragen und Fehlerfälle behandeln. Kompatibilität älterer Versionen beachten.
- **Keine Reflection auf versteckte `BluetoothA2dp.connect()`-APIs** und keine Annahme, dass das Finden eines Gerätes automatisch eine A2DP-Audioverbindung herstellt.
- Lautstärke nur über systemkonforme Audio-API steuern; nicht ungefragt globale Lautstärke maximieren.

**Technische Trennung:** Bluetooth-Geräteerkennung/Pairing, tatsächliche A2DP-Verbindung und Auswahl des aktiven Media-Ausgabewegs sind **unterschiedliche Schritte**. Ein normales Android-App-Privileg erlaubt nicht auf jeder Android-Version/OEM-Konfiguration sämtliche Schritte vollständig im eigenen UI. Wo erforderlich die offizielle Systemoberfläche integrieren.

## 11. Ultimate Ears – Analyse und Umsetzung anhand der Projekt-APKs

### 11.1 Erwartetes Verhalten

Nach Druck auf **Ultimate Ears**:
- Vorhandene/gekoppelte UE-Lautsprecher erkennen und nach Modellen anzeigen, ggf. Audio-Verbindungsstatus.
- Einen UE-Lautsprecher als **Haupt-Lautsprecher für die Musik** auswählen, über denselben systemkonformen Bluetooth-Audio-Pfad wie bei Standard-Bluetooth.
- **Zusätzliche UE-Funktionen nur nach belegter Protokollanalyse** anbieten: z. B. Gerätestatus, Akkustand, Remote-Ein-/Ausschalten, Gruppierung mehrerer kompatibler Geräte (`PartyUp`/vergleichbare Mechanismen), Lautstärkeregelung, Trennen.
- Die App muss auch dann Audio auf einem bereits verbundenen UE-Gerät ausgeben können, wenn die proprietäre Zusatzansteuerung nicht verfügbar ist.

**Wichtige Produktgrenze:** UE-Lautsprecher sind nicht notwendigerweise über alle Generationen/Modelle mit einem einzigen Gruppierungsprotokoll kompatibel. Prüfe insbesondere vorhandene BOOM-/MEGABOOM-/EVERBOOM-/EPICBOOM-/HYPERBOOM-Familien; unterstützte Modelle **nur nach nachgewiesener Kompatibilität** in UI und Doku ausweisen. Mehrere unabhängige A2DP-Verbindungen sind kein Ersatz für das herstellerspezifische Multi-Speaker-Protokoll.

### 11.2 Verbindliche Analysephase im Projekt-Hauptverzeichnis

1. **Inventarisierung** aller APK-Container und sonstiger relevanter Dateien: Name, Hash (SHA-256), Größe, Paketkennung, Version, minSdk/targetSdk, Signaturhinweis; bei Split-APK alle Splits korrekt zuordnen. Analyse im Ordner `analysis/`, Originale **niemals überschreiben**.
2. Werkzeuge, sofern vorhanden bzw. falls nötig lokal installieren: `aapt`/`apkanalyzer`, `jadx`, `apktool`, `dexdump`, `unzip`, `strings` sowie geeignete Manifest-/Ressourcenbetrachter. Bei Bedarf weitere legal nutzbare Tools begründet ergänzen.
3. Untersuche `AndroidManifest.xml`, deklarierte Permissions, Services, Receiver, Activities, Libraries, JNI-Binaries und Bluetooth-relevante Klassen/Methoden.
4. Suche nach **BLE**-Strukturen (`BluetoothGatt`, `BluetoothGattCharacteristic`, `scan`, `connectGatt`, UUIDs), **Classic Bluetooth** (`BluetoothSocket`, RFCOMM), Herstellernamen, `PartyUp`, `Double Up`, `group`, `volume`, `power`, `battery`, `equalizer`, Gerätekennungen und Kommandoframes.
5. Dokumentiere für jeden verdächtigen Protokollvorgang **den konkreten Fundort** (Datei/Klasse/Methode oder Ressourcenpfad), Datentyp, Nutzlast, Checksumme, Zustandsmaschine, Fehlercodes, Response-Handling, Security-/Pairing-Voraussetzungen und zugeordnete Lautsprechermodelle.
6. Prüfe, ob Protokollfragmente erst über native Libraries, dynamische Downloads oder serverseitige Komponenten sichtbar werden; ohne Beleg **kein blindes Erraten** von Bytekommandos.
7. Wenn echte Testhardware und Testberechtigung vorhanden: Ablauf mit bekannten Geräten und BLE-Logs/ADB/ggf. Bluetooth-HCI-Snoop verifizieren. **Nur eigene bzw. autorisiert getestete Lautsprecher**, keine Umgehung von Pairing/Sicherheitsmechanismen, kein Firmware-Patching.
8. Erstelle `docs/UE_APK_ANALYSE.md` mit einer **Feature-Matrix** pro Modell und Evidenzgrad: `aus APK bestätigt`, `an Hardware getestet`, `nur vermutet`, `nicht unterstützt`.
9. Aus bestätigten Funktionen einen sauber abgegrenzten Adapter implementieren (`UltimateEarsController`). Für nicht nachgewiesene Funktionen einen transparenten Fallback anbieten: **„Mit UE-App öffnen“** (wenn installiert) bzw. **„In Bluetooth-Einstellungen öffnen“**.
10. Keine fremden Ressourcen, Markenlogos oder Quellcode direkt kopieren; ggf. eigene neutrale UI verwenden. Etwaige Interoperabilitäts- und Lizenzfragen dokumentieren.

### 11.3 Funktionale Mindeststufe und optionale Ausbaustufe

- **MUSS:** UE-Geräte in der Bluetooth-Liste erkennen; durch Android zum Audiogerät verbinden lassen; Wiedergabe zuverlässig darüber ausgeben; Status/Fehler darstellen.
- **SOLL:** Aus APK-Analyse erkannte, tatsächlich getestete proprietäre Zusatzfunktionen in die App integrieren.
- **OPTIONAL:** Mehrere UE-Lautsprecher per nachgewiesen kompatiblem Herstellerprotokoll gruppieren; Gruppenstatus verwalten. Keine Scheinimplementierung einer „Multi-Speaker“-Taste.

## 12. Softwarearchitektur

Vorgeschlagene, bei Projektprüfung anpassbare Architektur:

| Bereich | Vorgabe / Empfehlung |
|---|---|
| Sprache | Kotlin |
| UI | Jetpack Compose + Material 3, responsive für Tablet/Smartphone |
| App-Struktur | Single-Activity, MVVM, ViewModels, StateFlow, klare Repository-Schicht |
| Musikwiedergabe | AndroidX Media3 / ExoPlayer, `MediaSessionService` für Hintergrundwiedergabe und System-Mediensteuerung |
| Persistenz | Room/SQLite für Tracks, Favoriten, BPM, Register und Queue; DataStore für Einstellungen |
| Dateizugriff | Android SAF / `DocumentFile` / `ContentResolver` mit persistenter URI-Berechtigung |
| Metadaten | Belegte ID3v2-Lese-/Schreibbibliothek oder eigene robuste kleine Tag-Schicht, Lizenz/Android-Kompatibilität prüfen |
| BPM-Analyse | Offline-Tempoerkennung mit dokumentierter Bibliothek/DSP-Pipeline und Korrekturfunktion |
| Waveforms | PCM-Dekodierung, Kanalanalyse, Downsampling und Cache |
| Bluetooth | Öffentliche Android Bluetooth APIs + System Media Output Switcher / MediaRouter, wo geeignet |
| UE | Modularer Adapter mit nachgewiesenen herstellerspezifischen Befehlen und System-Fallback |
| Hintergrundaufgaben | Coroutines + WorkManager, soweit passend, mit Abbruch-/Fortschrittsanzeige |
| Logging | Lokale, sparsame Diagnose; keine Cloudverbindung als Voraussetzung |
| Tests | JUnit/Integration/UI-Tests, manuelle Matrix realer Geräte |

**Android-Kompatibilität:** Ziel ist auch die Nutzbarkeit auf älteren Tablets, sofern die notwendigen AndroidX-Versionen dies erlauben. Als Ausgangspunkt **minSdk 26 (Android 8.0)** ansetzen; targetSdk/compileSdk auf einen gegenwärtig unterstützten und lokal verfügbaren Stand setzen, Berechtigungen und Foreground-Service-Anforderungen versioniert umsetzen. Vor Abschluss die tatsächlich gewählten Versionen dokumentieren. Keine überholten Libraries unreflektiert kopieren.

### 12.1 Datenmodell (Mindestumfang)

```text
MusicTrack
  id: Long/UUID
  uri: String
  displayFileName: String
  titleOriginal: String
  titleShown: String
  artist: String?
  album: String?
  danceType: DanceType?
  danceTagSource: String?
  durationMs: Long
  bpmOriginal: Double?
  bpmSource: TAG | ANALYZED | MANUAL
  bpmConfidence: Double?
  bpmOffset: Int                 // ganzzahlige BPM-Schritte
  isFavorite: Boolean
  available: Boolean
  waveformCacheKey: String?
  modifiedSignature: String?
  tagWriteStatus: PENDING | WRITTEN | READ_ONLY | FAILED

DanceType
  code: BCT | CHA | JVE | MBO | QST | RBA | SBA | SLF | SWZ | TGO | VWZ
  label: String
  aliases: List<String>

DanceSequence
  slot: Int                     // 1..5
  name: String
  danceCodesInOrder: List<DanceType>

SavedPlaylist
  slot: Int                     // 1..5, eigener Registerbereich
  name: String
  trackIdsInOrder: List<MusicTrackID>

PlaybackQueue
  mode: INSTANT | SEQUENCE | PLAYLIST | PREVIEW
  entries: List<ResolvedQueueEntry>   // Track-ID bereits konkret aufgelöst
  currentIndex: Int
  autoAdvance: Boolean          // Default true

AppSettings
  sourceTreeUri: String?
  danceTagFieldPriority: List<String>
  writeMp3Tags: Boolean
  autoAdvanceDefault: Boolean
  lastSelectedSpeaker: String?
  ...
```

**Hinweis:** In einer relationalen Room-Datenbank die geordneten Einträge vorzugsweise als eigene Tabellen mit `position` abbilden, nicht zwingend als ungeprüfte serialisierte Listen. Datenbankmigrationen vorsehen.

### 12.2 Module und Schnittstellen

```text
app/
  ui/               // Navigation, Compose-Screens, UI-Komponenten
  data/             // Room, Modelle, Einstellungen, Repositories
  media/            // MediaSessionService, Player, QueueManager
  metadata/         // Tag-Lesen, Tag-Schreiben, Tanzklassifizierung
  analysis/         // BPM-DSP, Waveform-Extraktion und Cache
  bluetooth/        // Scan, bonded devices, Audiowege
  ultimateears/     // UE-Modellabgleich und belegtes Protokoll
  workers/          // Library Scan / Metadaten / Analysejobs
  tests/ ...
docs/
  ARCHITEKTUR.md
  UE_APK_ANALYSE.md
  BPM_UND_TAGS.md
  TESTPLAN.md
  BEKANNTE_EINSCHRAENKUNGEN.md
README.md
```

Diese Struktur ist konzeptionell; eine abweichende idiomatische Gradle-Modulstruktur ist zulässig, solange Schichten und Zuständigkeiten klar bleiben.

## 13. Systemintegration, Berechtigungen und Ausfallverhalten

- Keine Root-Rechte, keine Modifikation des Android-Systems, keine zwingende Cloud oder Kontoregistrierung.
- `BLUETOOTH_SCAN` und `BLUETOOTH_CONNECT` je nach API-Version; entsprechende Altversionen korrekt behandeln. Androids Berechtigung „Geräte in der Nähe“ nutzerfreundlich erklären.
- Medienzugriff über SAF; den Quellordner im Fehlerfall erneut auswählen lassen. Nur benötigte Rechte anfordern.
- Hintergrundwiedergabe mit **Media3-MediaSessionService**, sichtbarer Medienbenachrichtigung sowie nötigen `FOREGROUND_SERVICE`/`FOREGROUND_SERVICE_MEDIA_PLAYBACK`-Berechtigungen und passendem Servicetyp.
- Android Audio Focus: Anrufe/Unterbrechungen, Ducking/Pauses, Headset-/BT-Disconnect, Bedienung über Sperrbildschirm.
- Wiedergabestatus und gespeicherte Register nach App-Neustart wiederherstellbar. Nicht automatisch ungewollt laut losspielen.
- Beim Verlust des Audiogeräts Musik standardmäßig **pausieren** statt überraschend laut über Handylautsprecher spielen. Erneute Verbindung anbieten.
- Lautstärke und Tempo nicht unmittelbar vor dem Start unerwartet verändern; gespeicherte BPM-Offsets sichtbar machen.
- Fehlerzustände: Ordner nicht verfügbar, keine MP3, Tanzkategorie nicht erkannt, null Favoriten, BPM nicht bestimmbar, Tag nicht beschreibbar, Bluetooth ausgeschaltet, Bluetooth-Permission verweigert, Lautsprecher nicht gefunden, Gerätewechsel fehlgeschlagen, UE-Gruppierung unbestätigt.
- Private Dateien lokal behalten; keine Telemetrie ohne ausdrückliche Einwilligung. APK-Analyse und Drittbibliothekslizenzen dokumentieren.

## 14. Konkrete Bedienabläufe / User Stories

### Ablauf A – Erststart

1. App starten → Begrüßungs-/Setupdialog.
2. „Musikordner auswählen“ → Android-Ordnerauswahl → Berechtigung speichern.
3. Musiksammlung scannen; Fortschritt zeigen, 11 Kategorien zuordnen, unbekannte Fälle anbieten.
4. Vorhandene BPM lesen, fehlende BPM im Hintergrund ermitteln.
5. Nach Schreibfreigabe BPM in `TBPM` und in `TIT2`-Anhang schreiben; Ergebnisse verifizieren.
6. Titel in Musikliste anzeigen. Erste Favoriten markieren.
7. Bei optionaler Lautsprecherauswahl Bluetooth-/UE-Geräte anzeigen und Audioausgabe über Android herstellen.

### Ablauf B – Spontan mehrere Tänze

1. „Sofort Tanzen“ öffnen.
2. Nacheinander `CHA`, `RBA`, `JVE` von rechts nach links ziehen.
3. Für jede Kachel wird ein zufälliger Favorit gewählt; „Danach“ zeigt den nachfolgenden konkret ausgewählten Titel.
4. „Durchlauf: AN“ ist bereits aktiv.
5. Play startet die Musik. Titel 1, 2, 3 laufen automatisch hintereinander; am Ende Stopp.
6. Bei „Durchlauf: AUS“ pausiert die Wiedergabe nach jedem Track und wartet auf manuelles Play/Weiter.

### Ablauf C – Tanzsequenz speichern

1. „Vorgefertigte Sequenz“ → Register 3.
2. `SWZ → TGO → CHA → RBA` anlegen, „Speichern“, Registername z. B. „Runde 1“.
3. App schließen und erneut öffnen: Register 3 ist unverändert vorhanden.
4. Starten: für jedes Symbol wird **ein zufälliger favorisierter** Track gewählt.

### Ablauf D – Konkrete Playlist speichern

1. „Playlist“ → Register 2.
2. `RBA` rechts antippen → links erscheinen alle Rumba-Lieder.
3. Titel antippen, „Anhören“, danach „Favorit“, danach „Hinzufügen“.
4. `JVE` auswählen, anderen Song „Hinzufügen“.
5. Reihenfolge prüfen, „Liste speichern“, App schließen.
6. Wiedereinstieg: dieselben konkreten Tracks sind in Register 2 gespeichert und abspielbar.

### Ablauf E – Tempo dauerhaft anpassen

1. Track mit gemessenen 120 BPM abspielen.
2. Dreimal `+` → Anzeige 123 BPM; tatsächlich geändertes Tempo, Tonhöhe weitgehend konstant.
3. „Speichern“ → Offset +3 BPM in Datenbank (und ggf. App-spezifischem ID3-Feld).
4. Song später erneut abspielen → startet mit Faktor `1,025` und effektiven 123 BPM.
5. ID3 `TBPM` bleibt 120; `TIT2`-Anhang bleibt `(120 BPM)`.

### Ablauf F – Bluetooth / Ultimate Ears

1. `🔊` antippen → bereits bekannte Lautsprecher erscheinen vorn.
2. Bei Bedarf „Alle sichtbaren Lautsprecher suchen“.
3. Gerät auswählen → Android-Pairing- bzw. Ausgabewähler, falls notwendig.
4. Aktiver Media-Ausgabeweg wird korrekt angezeigt.
5. Im UE-Reiter erscheinen nur nachgewiesene Sonderfunktionen; bei nicht belegter Gruppierung Verweis auf offizielle UE-App.

## 15. Test- und Abnahmekriterien

Die Umsetzung ist erst dann als abgenommen zu betrachten, wenn mindestens folgende Punkte belegt sind:

| ID | Bereich | Prüfkriterium |
|---|---|---|
| T01 | Scan | SAF-Ordner mit Unterordnern wird rekursiv importiert; Berechtigung bleibt nach Neustart erhalten. |
| T02 | Tanzarten | Alle 11 Symbole mit exakt geforderten Kürzeln; korrektes Tag-Mapping; Mehrdeutigkeiten sichtbar. |
| T03 | Favoriten | Markierung ist global, bleibt nach Neustart und Bibliotheksupdate erhalten. |
| T04 | Sofort Tanzen | Ziehen/Tap fügt Tanzart hinzu; Zufall wählt **nur Favoriten** der Kategorie. |
| T05 | Zufall | Nicht nötige Wiederholung vermeiden; fehlende Favoriten mit Hinweis behandeln. |
| T06 | Durchlauf | AN (Default) setzt fort; AUS stoppt nach jedem Track bis zur Bedienaktion. |
| T07 | Sequenzen | Fünf Register speichern **Tanzartenfolgen**, die beim Start zu Titeln aufgelöst werden. |
| T08 | Playlists | Fünf getrennte Register speichern **konkrete Track-IDs** und Reihenfolge. |
| T09 | Titelaktion | Anhören, Favorit, Hinzufügen und Liste speichern führen vier unterscheidbare Aktionen aus. |
| T10 | Player | Laufender/nächster Titel, Laufzeit/Restlaufzeit und Bedienbuttons funktionieren. |
| T11 | Stereo | Gesamttitel-Waveform mit getrenntem linken und rechten Kanal, Playhead und Cache. |
| T12 | BPM-Analyse | TBPM lesen; fehlende BPM ermitteln; zweifelhafte Werte korrigierbar. |
| T13 | BPM-Speed | Je `+`/`−` exakt 1 BPM; Tempo live verändert, Tonhöhe weitgehend erhalten. |
| T14 | BPM-Offset | „Speichern“ persistiert Offset; nach Neustart und erneutem Songstart automatisch wirksam. |
| T15 | MP3-Tags | `TBPM` = Original-BPM; `TIT2` erhält BPM-Suffix einmalig; sonstige Tags/Cover bleiben erhalten. |
| T16 | Tag-Fallback | Schreibgeschützte Datei wird nicht zerstört; App-Datenbank funktioniert weiter. |
| T17 | Bluetooth | Bekannte Geräte zuerst; Suche/Pairing-Flow; tatsächlichen Ausgabestatus anzeigen. |
| T18 | UE | APK-Bericht vorhanden; jede UE-Sonderfunktion hat Evidenz oder ehrlichen Fallback. |
| T19 | Ausfälle | Bluetooth-Audioverlust pausiert Wiedergabe; fehlende Dateien sind verständlich markiert. |
| T20 | Builds | `./gradlew assembleDebug` läuft erfolgreich; APK ist erstellt; installierbar, soweit Testgerät verfügbar. |
| T21 | Layout | Tablet Querformat und Smartphone Hochformat bedienbar, kein abgeschnittener Aktionsbereich. |
| T22 | Hintergrund | Bildschirmsperre/App-Wechsel unterbrechen laufende Wiedergabe nicht ungewollt. |
| T23 | Vorhören | Vorhören korrumpiert weder Playlist noch aktive Haupt-Queue. |
| T24 | Datenpersistenz | Register, Favoriten, Offsets, gewählter Musikordner und Einstellungen nach Neustart vorhanden. |

Zusätzlich Unit-Tests für die BPM-Formel, Tanzkürzel-Klassifizierung, Queue-Auflösung, Registertrennung und ID3-Titelsuffix; Instrumentation/UI-Tests für die zentralen Interaktionen. Testdateien mit ID3v2.3/2.4, Umlauten, langen Namen, CBR/VBR, Mono/Stereo, falschen/fehlenden BPM, fehlender Schreibberechtigung und beschädigten Tags verwenden.

## 16. Reihenfolge der Realisierung

**Phase 1 – Bestandsaufnahme / technische Risiken**
- Projekt und APKs erfassen, `docs/UE_APK_ANALYSE.md` beginnen.
- Android SDK/Gradle/Build-Umgebung prüfen, unterstützte Android-Versionen und Bibliotheken festlegen.
- Risikofunktionen mit kleinen Tests/Prototypen prüfen: SAF-MP3-Tag-Schreiben, Waveform, Time-Stretching, Bluetooth Audio-Routing.

**Phase 2 – Funktionaler Kern**
- Projektgrundgerüst, Room, SAF-Import, Metadaten, Tanzkategorien, Favoriten.
- Media3-Player, Audio-Fokus, MediaSession, aktueller/nächster Song, Fortschritt, Player-Controls.
- Sofort Tanzen und Durchlaufumschaltung.

**Phase 3 – Speicherung und Bedienung**
- Fünf Sequenzregister, fünf separate Playlistregister, Playlist-Editor, Vorhören, Speichern/Laden.
- Responsive Compose-Oberfläche inklusive Drag & Drop und Tap-Alternative.

**Phase 4 – Audioanalyse und BPM**
- BPM-Erkennung und Konfidenz/manuelle Verifikation.
- Stereo-Waveform mit Cache.
- +/− um je 1 BPM, Time-Stretching und Speicherung des Offsets.
- Sichere ID3-Updates mit Prüfung und Fallback.

**Phase 5 – Bluetooth und UE**
- Bekannte Geräte zuerst, Scan, System-Pairing und Audio-Ausgabewahl.
- UE-Adapter auf Basis der tatsächlich analysierten und ggf. getesteten APK-Protokollteile.
- Fallback auf System/UE-App, wenn Audio-/Gruppenprotokoll nicht öffentlich verfügbar oder unbestätigt.

**Phase 6 – Qualitätskontrolle und Auslieferung**
- Tests, Bedienabläufe, Edge Cases, Rechte/Datenschutz, Crash- und Performanceanalyse.
- Dokumentation, Installationsanleitung, Debug-APK und nachvollziehbarer Featurestatus.

**Arbeitsweise:** Jede Phase mit tatsächlich funktionierendem Code und überprüfbaren Teilergebnissen abschließen; keine Platzhalter als „fertig“ melden. Nicht unterstützte Features deutlich kennzeichnen, ohne den Rest der Implementierung zu blockieren.

## 17. Konkrete Artefakte und Ergebnisbericht

Am Ende bereitstellen:

1. Vollständiges Android-Studio/Gradle-Projekt mit dokumentierter Paketkennung und Bauanleitung.
2. Tatsächlich erzeugte Debug-APK unter dem Build-Output sowie bei Bedarf in einem klar benannten `dist/`-Ordner.
3. `README.md` mit Android-Mindestversion, Installation, notwendigen Berechtigungen, Ersteinrichtung und Bedienungsanleitung aller drei Modi.
4. `docs/UE_APK_ANALYSE.md` mit APK-Inventar, gefundener Protokollevidenz und UE-Modell-/Feature-Matrix.
5. `docs/ARCHITEKTUR.md` und `docs/BPM_UND_TAGS.md` mit Berechnungs- und Schreibsemantik.
6. `docs/TESTPLAN.md` mit Testresultaten und noch offenen Hardwaretests.
7. `docs/BEKANNTE_EINSCHRAENKUNGEN.md` mit transparent dokumentierten Android-/Herstellerbeschränkungen.
8. Kurzer Ergebnisbericht: Was funktioniert? Was wurde auf echter Hardware geprüft? Welche UE-Funktionen sind protokollseitig bestätigt? Welche Punkte sind noch offen?

### Definition von „fertig“

Nicht nur UI-Mockups: **Der Anwender muss einen Musikordner auswählen, Songs nach Tanzart sehen, Favoriten setzen, spontan eine Tanzfolge starten, Sequenzen und Playlists in je fünf Registern speichern, BPM anzeigen und ändern, eine echte Stereo-Waveform sehen sowie über einen tatsächlich verbundenen Bluetooth-Lautsprecher Musik hören können.** UE-Sonderfunktionen sind zusätzliche Integrationsziele, deren Realisierbarkeit durch die APK-Analyse und Hardwaretests belegt werden muss.

---

## 18. Technische Primärquellen für Claude Code

Zur Verifikation der aktuell benötigten Android-APIs und der ID3-Semantik:

- Android Bluetooth-Permissions: https://developer.android.com/develop/connectivity/bluetooth/bt-permissions
- Android Bluetooth-Profile / A2DP: https://developer.android.com/develop/connectivity/bluetooth/profiles
- Android Media-Routing / Output Switcher: https://developer.android.com/media/routing
- Android Storage Access Framework: https://developer.android.com/training/data-storage/shared/documents-files
- Android Media3 Background Playback: https://developer.android.com/media/media3/session/background-playback
- Android Media3 SonicAudioProcessor: https://developer.android.com/reference/androidx/media3/common/audio/SonicAudioProcessor
- ID3v2.3-Spezifikation (`TBPM`, `TIT2`, `TXXX`): https://id3.org/id3v2.3.0
- Offizielle Logitech-Hinweise zu Ultimate Ears (modellabhängig):
  - https://support.logi.com/hc/en-us/articles/15737936632983-Getting-Started-UE-EPICBOOM
  - https://support.logi.com/hc/de/articles/22067951753751-Erste-Schritte-UE-EVERBOOM

Dokumentationslinks sind Referenzen, keine Garantie für die Unterstützung aller Funktionen in einer konkreten APK oder Android-/Gerätekombination. Vor der finalen Implementierung die tatsächlich gewählten SDK-/Bibliotheksversionen und Hersteller-Modelle erneut prüfen.
