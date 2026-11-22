# UE APK analysis (Phase 1, work in progress)

Status 2026-11-22. Source material: the APKs in the project root (third-party, **not** in git). Decompiled output lives in
`analysis/*_jadx/` and is git-ignored. This file only records findings and where to find them (class names); no code is copied.

Evidence levels: `confirmed from APK` / `tested on hardware` / `suspected` / `not supported`.
**Nothing here is tested on hardware yet** (4 UE speakers are available, see "Next steps").

## 1. APK inventory

| File | Package | Version | targetSdk | Native libs | SHA-256 |
|---|---|---|---|---|---|
| `com.logitech.ueboom-7.22.0.355.apk` | `com.logitech.ueboom` (UE BOOM app) | 7.22.0.355 (355) | 36 | `libflacJNI`, `libdatastore_shared_counter` only (no protocol lib) | `018e9d6159311034327780480ee3798a7cdf31c5e7d174b6c496bf2254410e76` |
| `com.aimp.player-v4.31.1751__13.11.2026_.apk` | `com.aimp.player` (AIMP) | v4.31.1751 | 37 | not examined | `cfc9aa3e8bec8d3f1bc4eec8e2881829f1b8a5ee450ae15ab36131c174bdda4e` |
| `dj.music.pro.djing.remix.song-2.1.2.apk` | `dj.music.pro.djing.remix.song` (DJ Mixer Plus) | 2.1.2 | 34 | not examined | `396dacc763213f8a03e8dbbf98283cd9caf109ec2fb72eaaa81a6fe4d9f3330d` |

All three are single APKs (no splits). Only the UE BOOM app is relevant for the speaker protocol. AIMP and DJ Mixer Plus are
player references only and are not yet analysed. Tools used: `aapt2` (SDK build-tools 36.0.0), jadx 1.5.7 (winget).
The UE BOOM decompile finished with 157 jadx errors out of 11,862 classes; the protocol classes read cleanly.

## 2. UE BOOM app: findings

Permissions (manifest): `BLUETOOTH`, `BLUETOOTH_ADMIN` (max SDK 30), `BLUETOOTH_SCAN` (neverForLocation), `BLUETOOTH_CONNECT`,
location (max SDK 30), foreground service (connected device, media playback), `READ_MEDIA_AUDIO`, `RECORD_AUDIO`, internet.

### 2.1 Architecture (confirmed from APK)

The speaker protocol is implemented in plain Java/Kotlin, no native code. Package `com.logitech.ue.centurion`
with sub-packages `cpp` (current protocol "Centurion++"), `legacy` (older BLE and SPP devices), `grouping`
(`xup`, `apollo`), `features` (per-family feature tables). BLE is done through the RxAndroidBle library.

### 2.2 BLE GATT (confirmed from APK)

`cpp/connection/BLECharacteristics`:

| Name | UUID |
|---|---|
| PRIMARY_SERVICE | `7FD36E38-4680-4A77-BEA3-BEEAEECBF592` |
| POWER_SERVICE | `1b7e8251-2877-41c3-b46e-cf057c562023` |
| WRITE_CHARACTERISTIC (commands + notifications) | `748E2216-8B9A-4598-A0C6-2DEE1AF454DB` |
| AUTHORIZE_AND_REMOTE_POWER_CHARACTERISTIC | `5E9BF2A8-F93F-4481-A67E-3B2F4A07891A` |
| LONG_RESPONSE_CHARACTERISTIC (notifications) | `8F83DD07-E637-5CEA-A223-F1F3B64B73EE` |

`cpp/connection/CPPBLEConnection`: requests MTU 512, subscribes to notifications on the write, long-response and authorize
characteristics, sends commands by writing to the write characteristic. Authorize/power flag bytes: `0x42` authenticate,
`0xFF` power on, `0xAA` power off (`cpp/ble/BLEPowerCommand`: `AUTHENTICATE_ONLY(66)`, `POWER_ON(255)`).

Legacy GATT (`legacy/ble/BLECommand`): power-on `c6d6dc0d-07f5-47ef-9b59-630622b01fd3`, alarm
`16E005BB-3862-43C7-8F5C-6F654A4FFDD2`, broadcaster address `69C0F621-1354-4CF8-98A6-328B8FAA1897`, colour
`54F7F292-7EBB-4267-83C2-8E6EE7E881FF`, plus standard battery/name/firmware/serial characteristics.

### 2.3 Message format (confirmed from APK, partly)

`cpp/device/CPPMessage`: byte 0 = feature index, byte 1 high nibble = function id, low nibble = software id, rest = payload.
The feature index is device specific: the app first asks feature `iRoot` (id 0) and `iFeatureSet` (id 1) which feature ids the
speaker has, then maps id to index (`cpp/device/CenturionFeatureMapper`). So the framing resembles a HID++ 2.0 style design.
Still open: exact request/response encoding for each function, error codes, long-response reassembly.

### 2.4 Feature ids (confirmed from APK, `cpp/feature/Features`)

iRoot 0, iFeatureSet 1, iDeviceInfo 256, iDeviceName 257, iBatterySOC, iRemotePowerSet, iPowerState, iVolumeSet 512, iEQSet 513,
iXUpBroadcaster 516, iXUpReceiver (id still to read), iAlarm 518, iAVRCPcontrols 519, iBlockParty 520, iSourceControl 521,
iMagicButton 522, iVoiceAssistant 768 (list continues, not yet read to the end).

### 2.5 Models and grouping (partly confirmed)

Feature tables per family in `centurion/features/impl`: Kora, Maximus, Caribe, Titus, MotorCity, Puccini, MenHum, Chopin
(plus Unknown/Default). Feature flags: BLOCK_PARTY, PARTY_UP, DOUBLE_UP (+ sticky, balance, with Titus), WASP,
STICKY_PARTYUP, OUTDOOR, EQ/CUSTOM_EQ, REMOTE_POWER, REMOTE_RECONNECT, VOLUME_SYNC, VOLUME_32_STEP, STANDBY, OTA.
Example: Maximus has PARTY_UP from firmware 2.0.97, Titus from 2.0.79, MotorCity has BLOCK_PARTY, STICKY_PARTYUP, WASP, OUTDOOR.
The app also loads speaker info (model names, colours) from a web service, so the **model-name to family mapping is not
fully inside the APK**. Marketing names seen in strings: BOOM, MEGABOOM, ROLL, BLAST, MEGABLAST, WONDERBOOM, plus codenames.
Not found in this APK so far: EVERBOOM, EPICBOOM, HYPERBOOM (they may need a newer app or a different UE app).

### 2.6 The user's four speakers (confirmed from APK: `centurion/devicedata/DeviceType`)

| Speaker | App codename (type id) | Transport group | Feature provider | Features listed in provider |
|---|---|---|---|---|
| UE Boom 3 | Mendocino (8, Legacy) or MendocinoCR (11, CPP) | Legacy / CPP | MenHum | remote reconnect (fw 1.1.32), gesture controls, Block Party, WASP, outdoor, channel, multi custom preset |
| UE Boom 4 | MendocinoPlus (48) | CPP | not in the factory switch, so Default (to verify) | to verify |
| UE Epic Boom | Puccini (13) | CPP | Puccini | Block Party, gesture controls, channel |
| UE Ever Boom | Chopin (41) | CPP | Chopin | Block Party, gesture controls, channel, multi custom preset |

Notes: (a) the meaning of the third flag in the provider tables is not yet verified (jadx shows `false` for most entries), so
treat the lists as "named features", not as proof of support; (b) Epic Boom and Ever Boom list no PartyUp/Double Up
feature, but the user reports (2026-11-22) that all four speakers have been run together in PartyUp, so they work together
(evidence: observed by the user, not yet by us; the grouping path in the app is still to be found); (c) three grouping types exist in the
app (`GroupingType`: XUP, WASP, APOLLO) and which speaker uses which is still open; (d) the phone already knows BOOM 4,
EPICBOOM and EVERBOOM in its Bluetooth history (read-only check, 2026-11-22).

### 2.7 Wire protocol details (confirmed from APK: `cpp/device/CPPMessage`, `cpp/conductor/CPPConductor`, `cpp/utils/*`)

- **Request frame** (written to the write characteristic): `[featureIndex][function<<4 | swId][payload...]`.
- **Response/event frame** (notification): same layout. A reply matches on feature index, function and swId. **swId 0 = unsolicited
  event**, requests use a counter from 1 to 15 that wraps. Command timeout in the app: 5 s.
- **Error frame:** `[0xFF][featureIndex][function<<4 | swId][...]`. Keep-alive/NOP frame: `00 00 00`.
- **Multi-byte values are big endian** (MSB first, `DataPacker.add(short)`).
- **Feature discovery:** the root feature has index 0. `Root.GET_FEATURE` (function 0) takes the 16-bit feature id and returns
  three unsigned bytes: index, type, version. Ask for iFeatureSet (id 1) first, then `FeatureSet.GET_FEATURE_COUNT` (function 0,
  returns one byte) and `FeatureSet.GET_FEATURE_ID` (function 1, takes one byte). Feature indices differ between speakers, so
  never hard-code them.
- **Authorization:** notification on the authorize characteristic; status 0 = authorized, 1 = timed out. Power flags `0x42`/`0xFF`/`0xAA` see 2.2.
  Whether a bond/pairing is required before the authorize step is still open (to test on hardware).

Feature ids (16-bit) and functions (id in brackets, second number in the source is the minimum feature version):

| Feature | ID | Functions |
|---|---|---|
| iDeviceInfo | 256 | GET_HARDWARE_INFO(0), GET_FIRMWARE_VERSION(1), GET_SERIAL_NUMBER(2) |
| iDeviceName | 257 | GET_NAME(0), SET_NAME(1), GET_DEFAULT_NAME(2), GET_NAME_MAX_LENGTH(3); event NameChanged |
| iBatterySOC | 260 | GET_BATTERY_STATUS(0) → 3 bytes: real SOC, user SOC, charging state (0 none, 1 slow, 2 fast, 3 full, 4 error); event STATUS_CHANGE |
| iRemotePowerSet | 262 | GET_BLE_REMOTE_ON(0), SET_BLE_REMOTE_ON(1, 1 byte bool), SHUTDOWN(2) |
| iPowerState | 263 | GET_POWER_STATE(0); event POWER_STATE_CHANGE |
| iAutoSleep | 264 | GET_SLEEP_TIMER(0), SET_SLEEP_TIMER(1) |
| iEarcons | 265 | SET_LANGUAGE(0), ... |
| iVolumeSet | 512 | GET_VOLUME_LEVEL(0) → 1 byte, SET_VOLUME_LEVEL(1, 1 byte); event VOLUME_LEVEL_CHANGE |
| iEQSet | 513 | GET_EQ(0), SET_EQ(1), GET_EQ_MODES(2) |
| iXUpBroadcaster | 516 | SetBroadcastMode(0), GetBroadcastMode(1), AddReceiverToBroadcast(2), RemoveReceiverFromBroadcast(3), Get Variable/FixedReceiverAttributes(4/5), Get/SetStereoBalance(6/7), Get/SetStickyXUPFlag(8/9), SetSpeakerIdentificationSignal(10), SendDataOverBroadcast(11), ResetVolume(12) |
| iXUpReceiver | 517 | GET/SET_RECEIVER_PROMISCUOUS_MODE(0/1) |
| iAlarm | 518 | alarm functions 0 to 10 |
| iAVRCPcontrols | 519 | SEND_COMMAND(0), REQUEST_METADATA(1), GET_PLAYBACK_STATE(2) |
| iBlockParty | 520 | GET_STATE(0), SET_STATE(1), GET_GUEST_LIST(2), DISCONNECT_GUEST(3), GET_DEVICE_NAME(4) |
| iSourceControl | 521 | GetAvailableSources(0), GetActiveSource(1), SetActiveSource(2), GetCurrentSource(3) |
| iMagicButton | 522 | SetLEDState(0) |
| iSmartEQ | 523 | GET/SET_SMART_EQ_STATE |
| iVoiceAssistant, iAVS, iFarField | 768, 769, 770 | voice features, not relevant for DancePilot |
| iBluetoothCtrl | 771 | SET_DEVICE_DISCOVERABLE(0), GET_BT_STATE(1), REGISTER_APP_TO_WHITELIST(4), GET_HOST_BT_ADDRESS(5) |
| iStrettoUpgrade | 772 | firmware upgrade, **never to be used by DancePilot** |

PartyUp therefore runs over the XUp broadcaster/receiver features plus BLE advertising for the receivers
(`grouping/xup/*`, `XupReceiverBLEController`), and a separate WASP grouping path (`grouping/xup/wasp/*`) and an APOLLO path exist.
The payloads of these commands (add receiver, broadcast mode) are **not decoded yet**.

### 2.8 PartyUp / XUp payloads (confirmed from APK: `cpp/device/CPPDevice`, `xup/*`, `grouping/xup/*`, `legacy/ble/LegacyBLEDevice`)

Roles: one speaker is the **broadcaster** (master), the others are **receivers**. In this app version `groupingType()` always
returns XUP, so the WASP and APOLLO controllers are not reached through that function (open: whether newer speakers use them).
All values below are bytes in the payload; MAC addresses are 6 bytes in normal textual order (`10:94:...` is sent as 0x10 0x94 ...).

| Action | Feature / function | Payload |
|---|---|---|
| Set broadcast mode | iXUpBroadcaster (516) `SetBroadcastMode` (0) | `[state][audioOption]` |
| Read broadcast mode | `GetBroadcastMode` (1) | reply `[state][audioOption]` |
| Add receiver | `AddReceiverToBroadcast` (2) | `[MAC 6 bytes][receiverAudioMode]`; completion comes as event `AddReceiverResult`, the app waits up to 30 s |
| Remove receiver | `RemoveReceiverFromBroadcast` (3) | `[MAC 6 bytes]` (presumed, same helper as add; verify) |
| Receiver attributes | `GetVariable/FixedReceiverAttributes` (4/5) | `[MAC 6 bytes]`, results as events |
| Stereo balance | `SetStereoBalance` (7) / `GetStereoBalance` (6) | 1 signed byte |
| Sticky flag | `SetStickyXUPFlag` (8) / `GetStickyXUPFlag` (9) | 1 byte bool |
| Receiver status | event `ReceiverStatusNotification` (0) | `[state][3 more bytes][string, SSID-like name]` |
| Receiver accepts any request | iXUpReceiver (517) `SET_RECEIVER_PROMISCUOUS_MODE` (1) | 1 byte bool |
| Block Party on/off | iBlockParty (520) `SET_STATE` (1) / `GET_STATE` (0) | 1 byte bool |
| Receiver join (BLE, legacy GATT characteristic `69C0F621-1354-4CF8-98A6-328B8FAA1897`) | write on the **receiver** | `[broadcaster MAC 6][0x01 join][audio mode byte]`; leave = `[00 x6][0x00][0x00]` |

Codes:
- `broadcastState`: 0 disable, 1 scanning only, 2 broadcasting only, 3 scanning and broadcasting.
- `audioOption` (broadcaster): 0 Double Up (both speakers play the same), 80 stereo left, 96 stereo right, 112 stereo centre,
  144 / 160 / 176 reverse stereo right / left / centre.
- `receiverAudioMode`: 1 left, 2 right, 3 center (0 unknown).
- `receiverState`: 0 disconnected, 1 connected, 2 playing audio, 3 pause, 4 stop.
- For CPP speakers the default `joinToBroadcast` in `Device` returns "not supported over <type>", so the receiver join has to run
  over the legacy BLE characteristic. Whether Epic Boom (Puccini) and Ever Boom (Chopin) expose that characteristic is **unverified**.
- The broadcaster reaches the receivers over classic Bluetooth/SPP (the grouping factory only builds a controller for a device
  with an SPP connection), which is a second transport next to BLE.

Consequence for DancePilot: reading PartyUp state is feasible (get broadcast mode, receiver status), and configuring PartyUp
requires SPP plus BLE access to several speakers at once. That is a large risk, so DancePilot should first only **read** and
otherwise rely on the official UE app for grouping (system audio goes to the broadcaster, the group does the rest).

### 2.9 Observed on hardware: HCI snoop of the UE app, 2026-11-22 (evidence: `tested on hardware`, passive capture)

Setup: Galaxy A53 (Android 16) with the official UE BOOM app 7.22; Bluetooth HCI snoop log on; speakers Epic Boom, Ever Boom,
Boom 3, Boom 4. We only read the capture (17,512 packets); nothing was sent by us. Raw data stays in `analysis/_work/` (not in git).

Findings:
1. **PartyUp is configured purely over BLE.** The app connects to each speaker over BLE for a few seconds to a few tens of
   seconds, writes one command, and drops the link (local disconnect, reason 0x16). It reconnects about every 30 s.
   No RFCOMM/SPP traffic appeared in the capture (it could not be seen for Epic Boom or Boom 3/4). The Centurion++ service
   (`7FD36E38-...`) did **not** appear in the discovered characteristics of the two speakers whose discovery was captured
   (Epic Boom, Boom 3), so the BLE part of these speakers is the legacy GATT set.
2. **All four speakers expose the legacy join characteristic at the same handle** (value handle 0x0020, UUID
   `69C0F621-1354-4CF8-98A6-328B8FAA1897`; discovery captured for Epic Boom and Boom 3, writes accepted at the same handle on
   Ever Boom and Boom 4). Epic Boom and Ever Boom therefore **do** support the join write, which answers the open question in 2.8.
3. **Join command confirmed on the wire:** a WriteRequest to that characteristic with 8 bytes `[broadcaster MAC (6)][0x01 join][0x02]`.
   The last byte was 0x02 in every observed join, in all attempts. Whether it means "right/PartyUp" or something else is
   still open (the app's `GroupingBroadcastAudioMode` code, only one value observed).
4. **The receivers are told who the broadcaster is.** Each non-master speaker got the join write with the master's MAC.
   Attempt 1 had Epic Boom as master (Boom 4, Ever Boom, Boom 3 joined it) and did not produce a working group
   (user report); attempt 2 had Ever Boom as master (Epic Boom, Boom 4, Boom 3 joined it) and worked. The master is the speaker
   that has the classic Bluetooth (A2DP) link to the phone. Differences between the two attempts are not analysed yet.
5. **Forcing the classic Bluetooth connection** uses the legacy power characteristic (`C6D6DC0D-07F5-47EF-9B59-630622B01FD3`,
   handle 0x0003): write `[phone Bluetooth MAC (6)][0x01 connect or 0x04 connect forced]`. Observed twice: after the write
   with 0x04 the speaker opened the classic connection to the phone within about 5 s (Epic Boom 15:04:33 then 15:04:38,
   Ever Boom 15:09:30 then 15:09:35). This is how the app gets a speaker to connect for audio, and is the most relevant
   finding for DancePilot's speaker selection.
6. Discovered characteristics (same on Epic Boom and Boom 3): power `C6D6DC0D-...` (write), `16E009BB-...` (read/notify),
   alarm `16E005BB-...`, colour `54F7F292-...` (read), join `69C0F621-...`, and further vendor characteristics
   `4356A21C-...`, `03ED06EF-...`, `765C2F02-...`, `015C9EE9-...`, `8DA149B6-5D82-11E5-885D-FEFF819CDC9F`,
   `FD6C01C5-...`, `B8387326-...`, `5E72CCF6-...` (purpose not yet analysed).
7. The A2DP/AVRCP audio path to the master is plain Bluetooth, as expected.

Open: meaning of the last join byte, how the master is told to accept receivers (no write to the master was seen, so the
group seems to form from the receiver side), the notify characteristics for group status, and why attempt 1 failed.

### 2.10 Observed on hardware: second capture, Ever Boom as master (HCI snoop, 2026-11-22 15:22 to 15:26)

Sequence done by the user in the official UE app: Ever Boom as master, then Epic Boom, Boom 3, Boom 4 joined; volume up and
down; Boom 4 removed from the group. **Not exercised:** Stereo/Double Up change and dissolving the whole group. The user states that
Stereo mode is not possible with more than two connected speakers (only Double Up), which explains why it was not offered. The capture also contains unrelated traffic of another paired device (a smartwatch); that is ignored,
not analysed, and the raw log stays local.

Findings (evidence: `tested on hardware`, passive capture):
1. **Centurion++ runs over classic Bluetooth SPP (RFCOMM channel 2) on the Ever Boom.** Frame: `13 A0 <len LE16> <featureIndex>
   <function<<4 | swId> <data...> <crc8 as last byte of len>`. A reply carries the same feature index, function and swId. Long replies
   span several RFCOMM packets (the feature list is 317 bytes), so a stream parser is needed. The first two frames of a session
   carry one unexplained extra byte. The first thing sent after the channel opens is `02 00`.
2. **Feature discovery works as in the app code.** `FeatureSet.GET_FEATURE_COUNT` (reply 0x12 = 18) then `GET_FEATURE_ID` with start index 0
   returns the list as `[count][id16 big endian, type, version] x count`; list position = feature index on that device.
   Ever Boom, indices: 0 Root v2, 1 FeatureSet v1, 2 BatterySOC v3, 4 DeviceInfo v2, 5 DeviceName v2, 6 AutoSleep v2, 7 VolumeSet v3,
   8 Earcons v3, 9 EQSet v3, 10 StrettoUpgrade v1, 11 XUpBroadcaster v1, 12 XUpReceiver v1, 13 Alarm v1, 14 VoiceAssistant;
   entries 3 and 15 to 17 did not decode cleanly (unknown). Indices must be discovered per speaker.
3. **Volume:** `VolumeSet.SET_VOLUME_LEVEL` (function 1) with one byte; the reply is empty. Values 0x07 to 0x18 (7 to 24) were sent,
   about 10 steps per second. `GET_VOLUME_LEVEL` replied `0B 00` (level 11, plus a second byte 0). The maximum is not yet seen.
4. **Broadcast mode:** `XUpBroadcaster.GetBroadcastMode` replied `03 00`: state 3 (scanning and broadcasting), audio option 0
   (Double Up). `GetStereoBalance` replied `00`. The app polls both regularly.
5. **The master was never sent a command to accept the receivers.** No `SetBroadcastMode`, `AddReceiverToBroadcast` or similar
   appeared. The group formed only through the BLE join writes to the receivers (2.9), and the master was already in state 3.
6. **Group status event** (XUpBroadcaster function 0, about once per second, swId 0): `[count][count x (MAC 6 bytes + 4 flag bytes)]`.
   It lists the receiver-capable speakers that the master currently sees (the list flaps because it is a BLE scan result). In the flag
   bytes: byte 0 is `0x58` when not joined and `0x5A` when joined (bit 0x02); byte 1 gains bit 0x08 when joined. After the
   leave write, Boom 4's byte 1 changed (`0x68` to `0x61`, later `0x60`/`0x70`) and byte 0 went back to `0x58`. Bytes 2 and 3 were
   constant per speaker (Epic Boom and Boom 4: `04 xx`, Boom 3: `01 10`), meaning unknown (maybe protocol type and an id).
7. **Leave is confirmed:** write to the receiver's join characteristic `[00 x6][00][00]` (observed on Boom 4 at 15:24:39).
8. **Joining and forcing the audio link** were observed again exactly as in 2.9 (join writes to Epic Boom, Boom 3 and Boom 4
   in this order, about 5 s apart; the master Ever Boom got its classic connection after the force-connect write).
9. Battery: `BatterySOC.GET_BATTERY_STATUS` replied `57 50 00` (real 87 %, user 80 %, not charging).

Consequence: with only SPP (master) and BLE (join/leave on receivers), DancePilot could read volume, battery and group state of
the master and add or remove receivers. Writing volume looks safe (single byte, one value per request) but must be rate-limited.

## 3. Feature matrix (so far)

| Function | Evidence | Remark |
|---|---|---|
| Standard A2DP audio over Android | confirmed (public Android API) | needs no UE protocol |
| BLE discovery and connect | confirmed from APK (UUIDs above) | not tested |
| Battery level | confirmed from APK (GATT 0x2A19, iBatterySOC) | not tested |
| Remote power on (BLE) | confirmed from APK (flag bytes) | not tested; auth/pairing needs checking |
| Volume, EQ | feature ids confirmed, payloads open | |
| PartyUp / Double Up / Block Party grouping | feature flags and ids confirmed, wire format open | model compatibility open |
| Everything else | suspected / open | |

## 4. Next steps

1. Read payload encodings for iVolumeSet, iBatterySOC, iRemotePowerSet and the XUp broadcaster/receiver functions, including
   the authorize handshake and long-response handling.
2. Resolve model names to families (Kora, Maximus, ...) and write the per-model matrix. Check the other APKs for relevance.
3. Hardware test with the 4 speakers (BLE sniff via HCI snoop log or a small read-only GATT probe: list services,
   read battery and name only). Only the user's own speakers, no pairing bypass. Needs a connected test phone (none on USB or Wi-Fi adb right now).
4. Interop and licence note for the final docs (no code or logos are copied).
