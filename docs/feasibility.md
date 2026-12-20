# Feasibility: automatic playlists on the N88

What the badge can do, found by analysis, one recorded vendor-app session and tests with this project's own code. The
plan at the end became the app.

## What is confirmed

- The badge stores **several** media files: AVI files in folder `BAG` on its internal FAT file system. Swiping on the device switches between them, according to the quick-start guide.
- A single video loops on the device without a phone connection.
- Uploading is fully understood: handshake, framing, chunking, CRC and naming are all documented (see `protocol/n88-ble-protocol.md`).
- Free storage is small: about **4.3 MB** was free with three short clips on the device. At the vendor app's medium settings a 3-second clip at 24 fps takes about 550 KB.
- Upload speed is about **16–20 KB/s**.
- **Uploading with this project's own code works**: two numbered test clips were uploaded from a PC, the badge played them, and they appeared in the swipe order after the existing files. The vendor app connected normally afterwards (own test).
- The vendor app's "multiple images" feature does not create a device playlist. It renders a single slideshow video on the phone.
- The badge plays media only while **no** connection is active; while connected it shows a green Bluetooth screen (user observation, consistent with the recording). Every interaction with the badge therefore interrupts playback. The app must connect briefly, do its job and disconnect cleanly.
- A full session with this project's own app id works: bind, two-way authentication, device and badge info, free space and the file list (own test from a PC). The vendor app still connects normally afterwards.
- **The protocol works from Android:** a prototype on the user's phone ran the full session and uploaded a test clip (about 18 KB/s); the badge then showed the new clip.
- **When the badge is reachable:** on the green and the red pairing screen and on the QR-code screen, the own Android prototype connects within about a second, just like the vendor app (own test). **While a clip plays, the badge does not advertise at all**, so no app can reach it then. Consequence: as long as the badge still shows the QR code after a session, further uploads need no button press; while it plays, the user has to call up the pairing screen first. Leaving the QR-code screen after an upload takes one press in any case.
- The device advertises only the JieLi RTC function, not the music function. Standard JieLi play/next/previous controls are not available.
- The badge has its own on-device menu with power saving, flashlight, brightness, send/receive and **delete** (user observation). The vendor app has no Bluetooth commands for these settings, and its "memory full" message tells the user to delete files on the device. **Deleting from the app works** (own test): three own test clips were deleted one by one, the user's own files stayed untouched, and the free space returned to its earlier value. So the app can replace a playlist without the user deleting by hand.
- **Batch upload works:** several clips can be uploaded in one connection (own test, three clips).

## Playlist strategies (from AGENTS.md priority list)

| # | Strategy | Status | Notes |
|---|---|---|---|
| 1 | Playlist mode built into the firmware | **No evidence** | No such command in the vendor app or the badge protocol; no music function advertised. Swiping between stored files on the device is the only built-in switching; the badge does not rotate files on its own (user observation). |
| 2 | Upload once, then select files remotely | **Tested: does not work** | The badge accepts the JieLi "play file" request (`type = 1`) and even reports "play started", but after the session it still shows the clip that was selected before (own test). No other selection command is known. |
| 3 | Combine media into one long looping clip | **Confirmed feasible** | Uses only the confirmed upload path and works without any connection. Limited by storage: roughly 20–25 s at 24 fps medium quality. **Low frame rates work** (1 fps and one frame per 5 s, own test), so a playlist of still images needs only one stored frame per image and fits hundreds of images. Mixing video with still images in one clip is expensive, because the frame rate is fixed per clip and a still image then has to be stored once per frame; neither frame reuse through the AVI index nor empty frames work as a "hold" (own tests). |
| 4 | Re-upload on every change | Feasible but poor | 20–30 s per clip, visible interruption, flash wear. Fallback only. |

**Plan:** strategy 3 is the main path: the app renders a playlist into one looping clip, uploads it and
disconnects. Several playlists can be stored as separate clips and chosen by swiping. After an upload the
badge shows the new clip, so a "switch" from the app means uploading the wanted clip again (strategy 4),
which is acceptable for occasional changes.

**After every session the badge shows a QR-code screen** until the button is pressed once. This is the
device's normal behaviour: the vendor app's own "disconnect" ends the same way (own test and user
observation). The app should say so after each upload ("press the button once to start the clip"),
including background uploads.

**Photo playlists (own test).** Real photos, centre-cropped to 368 × 368 and shown one stored frame
per 5 s, play and change correctly. Measured frame sizes for six photos (five smooth, one detailed):

| JPEG `q:v` | 10 (vendor "low") | 7 (vendor "medium") | 5 (vendor "high") | 3 | 2 |
|---|---|---|---|---|---|
| mean KB per photo | 6.3 | 7.8 | 9.7 | 12.9 | 16.3 |
| detailed photo, KB | 11.6 | 14.8 | 18.5 | 25.3 | 32.2 |
| photos in 3.7 MB (mean) | about 610 | about 490 | about 400 | about 300 | about 240 |

`q:v` 10 looked poor even from a distance; `q:v` 5 was acceptable at about 20 cm but not pretty (user
judgement). Because a photo costs only one frame, the app can afford better quality than the vendor
app's "high" setting. In a side-by-side clip of six photos the user rated `q:v` 2 best: clearly better
than `q:v` 5 (the vendor's "high", rated poor in direct comparison) and better than `q:v` 2 with light
sharpening. **Decision: photos default to `q:v` 2, 4:2:0, no sharpening** (about 16 KB per photo,
roughly 240 photos in 3.7 MB). Full colour resolution (4:4:4) **stops the badge's player**
(black screen, no further frames), so the app must stay with 4:2:0 and validate frames before upload.

**Photo clips made on the phone (own test).** A prototype built photo clips entirely on the phone, without
FFmpeg: the platform image decoder crops and scales each photo (move and zoom), Android's JPEG encoder
writes the frame, and a small AVI writer of our own adds the container. Both clips played on the badge
with the expected pictures, timing and quality:

- **Container:** the writer reproduces the vendor/FFmpeg AVI layout byte for byte (checked against three
  clips that had played on the badge).
- **Quality:** Android JPEG quality 90 matches the chosen `q:v` 2 (SSIM 0.958 vs 0.957 against the
  source, PSNR 39.1 vs 39.0 dB), at about 9 % larger frames (17.4 vs 15.9 KB mean). Quality 90 is the default.
- **Scaling:** Android's decoder looks at four pixels for each new one when it makes a photo smaller. That shows as
  stairs on edges and dotted thin lines. The app now lets the decoder only halve the photo and does the rest itself
  (`Resample`). Against an ideal scaling, seven test pictures at two zoom levels went from 26–52 dB to 39–67 dB before
  JPEG compression, and from 26–49 dB to 30–50 dB after it, with equal or smaller frames. It takes about 0.1 s per photo
  (measured on a PC). Videos go through the same filter on the graphics chip. The shaders were run in a browser on three
  test pictures at 1080 and 2160 px: 34–48 dB before, 40–53 dB now, with frames of the same size.
  Compared on the badge: the old scaling was clearly worse, quality 95 looked the same as 90 and is larger, and fine grain
  against colour bands only looked grey. So quality 90 without grain stays.
- **Speed:** cropping and encoding six large photos (up to 6400 px wide) took about 0.3 s on a current phone.
- **Storage:** each photo is stored once. The clip runs at one frame per *g* seconds, where *g* is the
  greatest common divisor of all display times (for example 10 s per photo gives one frame every 10 s).
  Display times that share a large divisor (5, 10, 15, 30 s) therefore keep clips small.
- **One photo:** a clip of a single photo stores it twice, because a clip of only one frame has not been tried.
- **Safety:** every frame is checked (baseline, 4:2:0, 368 × 368, one scan) before it goes into a clip,
  and metadata is removed.

**Video clips made on the phone (own test).** The prototype also turns videos into clips on the phone:
the platform decoder (hardware H.264 and HEVC, including 4K at 60 fps and HDR, which is tone-mapped to
SDR) renders into an OpenGL texture, where the file's rotation, the crop and the zoom are applied before
the frame is scaled to 368 × 368. Output frames are taken on a fixed time grid (nearest source frame),
so any clip frame rate works, and several videos or parts of videos can follow each other in one clip.
In an offline check every output frame of six test clips matched a reference built with FFmpeg.
Converting seven short test clips took about 4 s. In a side-by-side test with the user's own video at a
similar storage cost, 24 fps (lower JPEG quality) and 12 fps (higher quality) looked best; 24 fps suits
fast motion, 12 fps is the general default, 8 fps (sharpest) is acceptable for calm scenes (user judgement).

**Requirement: photo framing with zoom.** The vendor app lets the user move the crop but not zoom in or
out (user observation). The app should offer moving **and** zooming the circular crop, with a preview
of the round screen.

**Requirement: badge menu language as a setting.** The badge's menus follow the language code the app
sends after every bind (`0x16`). The user finds the German menu translation poor and prefers English
(code 1). The app should offer the badge language as its own setting instead of copying the phone's
language (confirmed by the user). The vendor app sends the phone's language on each of its connections, so using it switches
the badge back.

**Requirement: playback without the phone.** The badge must be able to play on its own, without a
phone nearby. Because any connection stops playback, standalone playback is in fact the badge's
normal mode, and strategy 3 fits it directly: the app renders a playlist into one looping clip,
uploads it and disconnects. Several playlists can be stored as separate clips and chosen by swiping
on the badge. The limit is storage (about 4 MB free), not the phone. Live switching from the phone
(strategy 2) stays an optional extra.

## Hardware tests needed (each with synthetic, numbered test media)

1. ~~Connect, bind and authenticate with this app; disconnect; confirm the vendor app still connects normally.~~ Done from a PC and from the Android prototype (see "What is confirmed").
2. ~~Upload a numbered 368×368 MJPEG test clip and confirm visually.~~ Done from a PC.
3. ~~Browse `BAG`, then send file-browse `type = 1` for a specific test file and watch the display.~~ Done: the badge reports success, but the shown clip does not change.
4. Subscribe to all notifications and swipe on the badge to see whether events arrive.
5. ~~Upload test clips at low frame rates and check display duration and looping.~~ Done: 1 fps and 0.2 fps work; frame reuse through the index does not. Empty (zero-length) frames are skipped, so they cannot hold a still image either. Still open: a still JPEG file.
6. ~~Delete only the test files the app uploaded.~~ Done (see "What is confirmed").
