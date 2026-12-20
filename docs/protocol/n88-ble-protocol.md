# N88 e-badge: BLE protocol notes

Independent notes on how the N88 badge communicates over Bluetooth Low Energy. They come from one
recorded session with the author's own device and from interoperability analysis of the vendor app.
The notes contain no device addresses or other identifiers.

**Evidence labels**

| Label | Meaning |
|---|---|
| **[C]** | Confirmed in a recorded BLE session with the real device |
| **[S]** | Confirmed by static analysis only; not yet observed on the device |
| **[H]** | Hypothesis; must be tested on hardware before it is relied on |
| **[?]** | Unknown |

Firmware observed: reported version string `2.711.1.0.6`, JieLi AC697x platform **[C]**.

---

## 1. Discovery

- The badge advertises as **LE only**, with flags `0x05` (limited discoverable, BR/EDR not supported) **[C]**.
- Complete local name: `N88`. Appearance: `0x00C0` (Generic Watch). 16-bit service UUID list: `0xFD00` **[C]**.
- Advertising type: connectable undirected (`ADV_IND`), with a **public** device address **[C, own test]**. The vendor app also connects with a public peer address type **[C]**.
- Manufacturer-specific data (AD type `0xFF`): **[C]/[S]**

  | Offset | Size | Meaning |
  |---|---|---|
  | 0 | 1 | device type tag; `0xB3` = badge |
  | 1 | 1 | shape tag (round) |
  | 2 | 6 | device address |
  | 8 | 2 | product id, little-endian |

- According to the quick-start guide, the badge only accepts connections in pairing mode. To enter it, short-press the Bluetooth button; the badge then shows a QR code **[C]**. No BLE bonding or encryption was used **[C]**.

## 2. GATT layout [C]

| Handle | Service / characteristic | Properties | Used for |
|---|---|---|---|
| 0x0004 | Service `AE00` | | JieLi RCSP channel |
| 0x0006 | `AE01` | write without response | RCSP app → device |
| 0x0008 | `AE02` (+CCCD 0x0009) | notify | RCSP device → app |
| 0x000A | Service `c2e6fd00-e966-1000-8000-bef9c223df6a` | | vendor control channel ("A2D") |
| 0x000C | `…fd02` | write, write without response | control app → device |
| 0x000E | `…fd01` (+CCCD 0x000F) | notify/indicate | control device → app |
| 0x0011 | `…fd03` (+CCCD 0x0012) | read, write, notify | control (config requests) |
| 0x0014 | `…fd04` | write without response | not used in the capture |
| 0x0016 | `…fd05` (+CCCD 0x0017) | notify | not used in the capture |
| 0x0018 | Battery Service `180F` / `2A19` | read, notify | battery level |

- ATT MTU negotiated: **517** (the device accepts 517). LE data length: 251. Connection interval after setup: 37.5 ms **[C]**.
- Attribute handles can differ in other firmware versions, so resolve them by UUID after service discovery.

## 3. Connection sequence [C]

Order as recorded. Times are relative to the LE connection.

1. Service discovery; enable CCCDs for `fd01`, `fd03`, `AE02`. Exchange MTU 517.
2. **Control channel: bind** (§4, command `0x60`). The device answers `0x61` with its firmware version strings.
   For an app id the badge has not seen before, it first sends a short `0x61` with state `2` (one-byte
   payload) and then, about 1 ms later, the full response with state `0`. This happens whenever the badge
   is not bound at that moment (first bind, or after an unbind); a reconnect after a disconnect without
   unbind gets state `0` directly **[C, own test]**. The vendor app acts only on states `0` and `1` and waits up to
   30 s for one of them **[S]**, so state `2` is interim.
3. Control channel: set time (`0x02`), set language (`0x16`). Language codes follow the vendor app's
   mapping (for example `1` English, `6` French, `7` German) **[S]**. Without `0x16` the badge switches its
   own menus to English after a bind; the next vendor-app session restores the language **[C, own test]**.
4. **RCSP authentication** (§5) on `AE01`/`AE02`. The device ignores RCSP commands until it succeeds **[C]**.
5. RCSP: Get Target Info (`0x03`), Get Device Config Info (`0xD9`), Set Sys Info with RTC time (`0x08`), Get Sys Info (`0x07`).
6. Control channel: badge info request (`0xC6`, sub-command `0x01`) → screen size, media size, free space.
7. To end the session, the vendor app sends **unbind** (`0x62`, payload `01`) on "disconnect device", then the link drops **[C]**.

**Display while connected [C observation]:** while connected the badge shows a green Bluetooth
"connected" screen instead of media. It shows uploaded media only **after** the connection ends. In the recording the link stayed open for about 50 s after the upload finished
without further traffic, and playback started only after the vendor app sent unbind and disconnected.
Which layer keeps the badge in its "connected" state is not known yet: the LE link itself, the vendor
bind session, or the RCSP session **[?]**. An app should therefore keep connections short and end them
cleanly after each job.

**Connection without bind [C, own test]:** a plain LE connection (MTU 517, notifications enabled, no
bind) already stops playback and shows the Bluetooth screen. In one run the symbol flickered between
red and green and the link was gone within about 36 s; in a later run the screen stayed green and the
link was still up after 30 s. The vendor app sends the bind about 1.5 s after connecting.

**Screen after the session [C observation, own test]:** after a disconnect the badge shows a QR-code
screen, both with and without a preceding unbind. After unbind and disconnect it first shows a red
pairing screen for about 5 s. The QR-code screen then **stays** (still shown after a minute) until the
user presses the button. The vendor app's "disconnect" ends the same way **[C observation]**; it encodes the device id that also appears in the manufacturer data. Leaving
it shows the last selected or the newly uploaded file.
The user also reports that the badge can keep showing "connected" after the phone's Bluetooth was
switched off, until the device is removed in the vendor app.

**When the badge accepts a connection [C observation, own test]:** the PC test tool could connect only
while the badge showed its green pairing screen, which the user calls up with the button. While the
QR-code screen was shown, attempts failed at once ("Unreachable"), or no advertisement arrived at all.
While a clip was playing, the PC received no advertisement at all in an 8-second scan.
The vendor app on the user's phone, in contrast, connected **automatically from the QR-code screen**,
without any button press.

**Android prototype on the same phone [C, own test]:** the full session (bind, two-way authentication,
badge info, file list, upload, unbind) works from Android with the same frames as from the PC. An
upload of 293 KB took 16.2 s (about 18 KB/s). The phone holds no OS-level bond with the badge. A
direct connection request like the vendor app's (`autoConnect = false`, LE transport, 30 s timeout,
repeated) **[S]** connected in about 1 s while the user saw the **QR-code screen**, about a minute after
the previous session. In that state the phone received about 8 connectable legacy advertisements per
second. **While a clip was playing, the phone received no advertisement at all in 30 s** (legacy and
extended scan, all PHYs), so no central can connect then. An earlier 90 s attempt that failed and
connected only after the user called up the pairing screen fits this. The badge is therefore reachable
on the pairing screen and on the QR-code screen, not during playback. Why the PC could not connect
from the QR-code screen is not known; it is not a property of the badge's own rules, because the phone
connects in the same state. At the start of one test, about 3 minutes after the previous session, the
badge showed the red pairing screen instead of the QR code (user observation); whether these screens
alternate over time is open. **The red pairing screen accepts connections too** (connected in 0.2 s,
own test with the user noting the screen).

**Target Info, function attribute (type 4) [C]:** function mask `0x00000004`, so the device advertises
only the RTC function. The JieLi BT and music functions (mask bits 0 and 1) are **not** advertised. The
standard JieLi music controls (play/pause, next/previous, play mode) are therefore not expected to work.

**Silence [C, own test].** The badge ended a ready connection about 10 seconds after the last message. An app that waits
for its user should ask for something harmless now and then, such as the badge info.

## 4. Control channel ("A2D", service `fd00`) [C]/[S]

Frame (all integers little-endian):

```
0x9E | checksum | flags | cmd | len (u16 LE) | payload[len]
```

- `checksum` = 8-bit sum of all bytes from `flags` to the end of the payload.
- `flags` = `ack<<7 | (seq & 0x0F)<<3 | long<<2 | needsAck<<1 | isResponse`. `seq` runs from 0 to 15 and then wraps. `long` is set when the payload is longer than 14 bytes.
- The device acknowledges with `cmd = 0xFF`; the payload names the acknowledged command.

Commands relevant to the badge:

| cmd | Direction | Name | Payload |
|---|---|---|---|
| `0x60` | app→dev | bind request | 13 bytes: flags (12/24h, language) + app-generated id (twice) |
| `0x61` | dev→app | bind response | state (0 = ok, 1 = device requests unbind, 2 = interim, see §3), firmware/protocol versions, feature bytes |
| `0x02` | app→dev | set time | year (u16), month, day, hour, minute, second |
| `0x16` | app→dev | set language | language code; vendor mapping e.g. 1 = English (also its default for unlisted languages), 7 = German **[S]** |
| `0xC6` | app→dev | badge info request | `01` = size + memory; `20 01` = media config |
| `0xC7` | dev→app | badge info response | sub `01`: screen w/h (u16), media w/h (u16), **free space in KiB (u32)** |
| `0xDC` | app→dev | announce file type | `0x0C` = badge media; device ACKs with `0xFF … DC` before a transfer |
| `0x62` | app→dev | unbind | sent by the vendor app on "disconnect device" |

Values observed for the N88: **screen 360×360, media 368×368**. Free space was 4,324 KiB before the upload
and 3,772 KiB after it **[C]**.

## 5. RCSP authentication [C]

The handshake runs on `AE01`/`AE02` as raw bytes, outside the RCSP framing:

1. app → `00 ‖ rand16`
2. dev → `01 ‖ E(rand16)`; the app verifies it.
3. app → `02 'p' 'a' 's' 's'`
4. dev → `00 ‖ rand16'`
5. app → `01 ‖ E(rand16')`
6. dev → `02 'p' 'a' 's' 's'`

`E` is the standard **Bluetooth E1 authentication function** (SAFER+ based, Bluetooth Core
Specification, Vol. 2 Part H), applied with a fixed vendor key and a fixed address. An independent
implementation reproduced both challenge/response pairs from the recording byte for byte. The
constants are part of the implementation source.

## 6. RCSP framing (JieLi) [C]

```
FE DC BA | flags | opcode | len (u16 BE) | [status] seq | payload | EF
```

- `flags`: bit 7 = command (vs. response), bit 6 = response expected.
- Responses carry `status` (0 = ok) before `seq`. `len` counts everything between the length field and `EF`.

Opcodes seen or required for the badge:

| Opcode | Name | Seen |
|---|---|---|
| `0x01` | data (carries file-transfer payload) | [C] |
| `0x03` | get target info | [C] |
| `0x07` / `0x08` | get / set system info (RTC) | [C] |
| `0x0C` / `0x0D` | start / stop file browse | [C] |
| `0x0E` | function command (JieLi: music next / previous / play mode) | [C] own test: music "play next" (`01 03`) is refused with status 1; target info reports only the RTC function, see below |
| `0x1B` | start large file transfer | [C] |
| `0x1C` | stop large file transfer (device → app, status) | [C] |
| `0x1D` | large file transfer op (device requests data) | [C] |
| `0x1E` | cancel large file transfer | [S] |
| `0x1F` | file browse delete | [C] own test |
| `0x20` | large file transfer: get final file name (device → app) | [C] |
| `0x21` | notify prepare environment | [C] |
| `0x23` | delete file by name | [S] |
| `0x27` | device parameter extension | [C] |
| `0xD9` | get device config info | [C] |

**Supported functions [C, recorded target info]:** the target info response (`0x03`, attribute type 4)
reports the function mask `0x00000004`, i.e. only the RTC (clock) function; the music/player function
that JieLi's next / previous / play-mode commands (`0x0E`) belong to is not offered. The SDK build string
in the same response is `jl_sdk_ac697_publish` (JieLi AC697 series). Remote "next clip" commands are
therefore not expected to work, in line with the play-file test in §7, and the one tried was refused
(status 1, own test).

## 7. Storage and file browse [C]

- The badge has a FAT file system with a folder `BAG` that holds the media files. In the recording it held three AVI files before the upload: two videos and one bullet-comment clip.
- **File browse** (`0x0C`) payload, all big-endian: `type(1) readNum(1) startIndex(u16) devHandle(u32) pathLen(u16) path(u32 clusters…)`.
  `type` = 0 lists a folder. Entries return as `flags(1) cluster(u32) index(u16) nameLen(1) name`; the name is UTF-16LE when the flag marks it as Unicode.
- **Remote "play this file" [C, own test]:** the same command with `type = 1` and the full cluster path is the JieLi SDK's generic "play file" request. The vendor app never uses it for the badge. The N88 accepts it (status 0) and then sends command `0x0D` with reason `2`, which the JieLi SDK treats as "play started". The app must answer `0x0D` with status 0; otherwise the device repeats it about every 6 s. **It has no visible effect:** with test clip 2 selected by hand, a request for test clip 1 was confirmed, but after the session the badge still showed clip 2. Remote selection of a stored file is therefore not available this way.
- **Swipe order [C observation]:** new uploads are appended at the end of the `BAG` listing (next index). Swiping follows that listing order and wraps around from the last file to the first.
- **[?]** Whether swiping on the badge sends any notification to the app.
- **[C]** The vendor app's badge path never deletes files. Free space did not change apart from the new file (4,324 → 3,772 KiB), so the firmware did not remove older files on this upload. What happens when the flash is full is unknown **[?]**.
- **Deleting a file [C, own test]:** RCSP `0x21` with payload `01` (prepare delete), then `0x1F` with
  `last (1 byte) | device handle (BE32, 2) | type (1 = file) | cluster (BE32)`, the cluster taken from a
  fresh browse result. Both answer status `0`. The file disappears from the listing at once, the
  remaining files keep their clusters and move up in index, and the free space grows by the file size.
  This follows the JieLi SDK (`DelDevFileCmd`) **[S]**. The same prepare command with payload `02`
  belongs to **formatting** the storage in that SDK and must never be sent. An own app should delete
  only files it uploaded itself and compare the listing before and after each delete.

## 8. Upload (large file transfer) [C]

1. Control channel: announce file type `0x0C` and wait for the ACK.
2. RCSP `0x21` (prepare, payload `00`) and `0x27`.
3. RCSP `0x1B` start: `size(u32 BE) crc16(u16 BE) tempName(ASCII, NUL-terminated)`. The response contains the **maximum payload size per packet**: 490 bytes.
4. The device drives the transfer with `0x1D` requests: `op(1) length(u16) offset(u32)`, usually 3,920 bytes (8 × 490). It asks for offset 490 onwards first and **for the header block at offset 0 last**.
5. The app answers each request with RCSP data frames (`0x01`, no response expected): `0x1D ‖ index(1) ‖ crc16(u16 BE) ‖ chunk ≤ 490`.
6. The device sends `0x20`; the app replies with the final file name: `\U` + UTF-16LE name, NUL-terminated, for example `v_<epoch-ms>.avi`.
7. The device sends `0x1C` (status 0 = success).

- CRC: **CRC-16/XMODEM** (poly 0x1021, init 0), per chunk and over the whole file. Both were verified against the recording.
- Measured throughput: about **20 KB/s**, so 563 KB took 28.5 s. Own uploads from a PC: 293 KB in 18.1 s and 340 KB in 21.9 s (about 16 KB/s) **[C, own test]**.
- During the transfer the badge shows an upload screen. After the session it shows the QR-code screen; leaving it shows the **newly uploaded** file **[C observation]**.

**Several files in one session [C, own test]:** three uploads ran back to back in one session, each
with its own steps 1 to 7 and a new name; all three were accepted and appear in `BAG` in upload order.

## 9. Media format [C]/[S]

| Property | Value |
|---|---|
| Container | AVI (RIFF), legacy `idx1` index |
| Video | MJPEG (`MJPG`), baseline JPEG frames |
| JPEG layout | the vendor frames are JFIF, quantisation table, Huffman tables, baseline frame header, one scan. Frames from Android's encoder (two quantisation tables, optimised Huffman tables) display correctly once their header segments are put into this order **[C, own test]**; their original order (Huffman tables after the frame header) was not tried. Frames without the JFIF segment also display **[C]** |
| Chroma subsampling | **4:2:0 only [C, own test]:** a frame encoded with 4:4:4 (full colour resolution) was not shown; the screen stayed black and the clip did not advance any further. An app must encode 4:2:0 and should check every frame before upload |
| Size | 368 × 368 (the screen is 360 × 360, round) |
| Frame rate | the vendor app offers 8 / 12 / 16 / 24 fps; **1 fps, 0.2 fps (one frame per 5 s) and 0.1 fps (one frame per 10 s) also play correctly and loop [C, own test]** |
| Frame reuse | **not supported [C, own test]:** a clip whose `idx1` pointed 120 entries at 3 stored frames (8 fps) showed the 3 frames quickly in file order, so the badge reads `movi` sequentially at the header rate and does not follow the index |
| Empty frames | **skipped [C, own test]:** zero-length `00dc` chunks (39 after one still frame, 8 fps) did not hold the previous picture; the still frame flashed briefly and playback went on with the next real frame, so empty chunks take no display time |
| Quality | the vendor app uses JPEG `q:v` 10 / 7 / 5 (low / medium / high). For photos, `q:v` 10 looked poor even from a distance and `q:v` 5 was acceptable at about 20 cm (user judgement, own test) |
| Audio | optional PCM s16le, 16 kHz, mono **[S]** |
| Frame size | frames of up to 36 KB played fine. A clip with frames of up to 47 KB showed a short sideways fault, although the file was correct and its transfer confirmed; a limit in the player is likely but not proven **[S, own test]** |
| Still images | single JPEG files are also accepted by the transfer path **[S]**; display not yet verified |

Recorded example: 72 frames at 24 fps (3.0 s), about 7.7 KB per frame, 563 KB in total.

## 10. Open questions for hardware tests

1. **[H]** File browse `type = 1` selects and displays a stored file (playlist strategy 2).
2. **[?]** Notifications when the user swipes on the badge.
3. ~~Deleting files~~ Done with `0x1F` on own test files (§7). `0x23` (delete by name) was not needed.
4. **[S]** JPEG still images: do they display, and for how long?
5. **[?]** Behaviour of long AVIs, low frame rates (1–4 fps) and zero-length "repeat previous frame" chunks. Together these decide how efficient combined playlist clips can be.
6. **[?]** Total flash size; only free space is reported.
7. **[?]** Which connection layer blocks playback (§3). Partly answered: the LE link alone already stops playback, and a disconnect without unbind also ends the "connected" screen **[C, own test]**.
8. **[?]** Which stored file the badge shows after an upload and after a power cycle. (It does **not** rotate files on its own; it switches only on swipe **[C observation]**.)
9. **[?]** The on-device menu offers power saving, flashlight, brightness, send/receive (badge-to-badge exchange between two badges, not phone-related) and delete **[C observation]**. No Bluetooth command for these was found in the vendor app. Whether the device reports changes (for example a deleted file) over the control channel is unknown.
10. **[C, mostly answered]** When the badge accepts a connection (§3): on the pairing screen and on the
    QR-code screen, from the vendor app and from an own Android app alike; not during playback, when it
    does not advertise. The red pairing screen accepts connections as well. Still open: why a PC failed on
    the QR-code screen.
11. **[?]** Battery level: reading `2A19` from Windows returned no data. The vendor app does not read it in
    the recording; check on Android.
