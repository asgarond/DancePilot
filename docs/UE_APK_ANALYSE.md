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
feature, so classic PartyUp between all four speakers is **suspected not supported**; (c) three grouping types exist in the
app (`GroupingType`: XUP, WASP, APOLLO) and which speaker uses which is still open; (d) the phone already knows BOOM 4,
EPICBOOM and EVERBOOM in its Bluetooth history (read-only check, 2026-11-22).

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
