# ADR 0002: Screens and flow

- Status: accepted
- Date: 2026-12-15

## Context

The visual direction is "stationery, sparing" (calm paper surfaces in the Korean Indie palette, with
a ticket stub for playlists, folder tabs for navigation and one taped note after an upload). The app
is in German only. Its texts are short and friendly.

## Decision

| Topic | Decision |
|---|---|
| Navigation | Two tabs, *Playlists* and *Badge*. App settings sit behind a gear icon on the playlists screen. |
| Pairing | The badge shows its QR code; the app finds it with a Bluetooth scan. No camera permission. |
| Video motion | *Ruhig / Normal / Schnell* = 8 / 12 / 24 frames per second, default *Normal*. A clip has one frame rate, so the setting applies to the whole playlist and is shown on the playlist screen once it holds a video. |
| Uploading | A new playlist is added to the badge while there is space; otherwise the app asks which clip may go. |
| Mixed playlists | Photos and videos may be mixed. The expected size is shown before uploading, because in a clip with videos every second of a photo costs as much as video. |
| Photo framing | Move and zoom inside the round visible area; display time per photo. |
| Deleting | Always asks first. Clips that were not made by this app stay visible and can be deleted one by one. |
| Appearance | Light, dark or as the phone; text size follows the phone. |

Flow: first start → connect badge → playlists → playlist → photo or video → upload → done note.

## Consequences

- Sizes are estimated before rendering; the estimate is calibrated with measured clips.
- The badge screen needs a listing of all files on the badge, including clips from other apps.
