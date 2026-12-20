# 0004: Personal touches, background upload and GIFs

Status: accepted (2026-12-15)

## Context

The user tried the flow from [0003](0003-flow-after-first-badge-test.md) on the phone and asked for:

- zooming out further than the picture's size, and playing videos in the editor;
- a hint that the upload goes on when the app is left, and a message when it is done;
- a cover picture per playlist, and ways to make the app more personal;
- the badge settings next to the app settings;
- the badge's battery level;
- an own picture as the app icon;
- moving GIFs.

She decided each point separately. The design direction ("stationery, sparing") stays: decoration
only on the ticket stub, the tabs and the one taped note.

## Decision

- **Zoom out.** The zoom goes down to 0.5×. Around a smaller picture the frame is filled with a
  blurred, slightly dimmed copy of the picture (default), black, or a colour of the palette, chosen
  per photo or video. The editor preview and the clip use the same backdrop. A calm backdrop costs
  little storage.
- **Video preview.** The video editor plays the chosen part in a loop, silent, framed like on the
  badge. Moving and zooming still work while it plays.
- **Background upload.** An upload runs in a foreground service (type `connectedDevice`) with a
  progress notification and a cancel action. At the end a notification says the clip is on the badge
  or that it failed. The upload screen says that the app can be left. The notification permission is
  asked for at the first upload; without it the upload still runs.
- **Cover picture.** Every photo or video can be made the playlist's cover ("Titelbild"). It sits
  round in the ticket stub, like the badge. Without a choice it is the first item. The number of
  items moves to the line under the name.
- **Personal touches.** Ticket colour per playlist (kraft paper, sage, dark green, plum), accent colour
  of the app (dark green, sage, plum; the light sage is deepened for a contrast of at least 4.5 : 1),
  an own name for the badge (tab, title, start screen), and the washi tape pattern of the "done" note
  (plain, striped, dotted).
- **Settings.** Badge name, badge menu language and "connect another badge" move to the settings
  screen. The badge tab shows only space, battery and clips, with "Aktualisieren". The start screen
  shows the badge as one quiet line under the title, as in the chosen design.
- **Battery.** After connecting, the app reads the standard Battery Service level (a read only, no
  write). It is shown on the badge tab; below 20 % the start screen, badge tab and playlist screen
  suggest charging before an upload. If the badge does not report it, nothing is shown.
- **App icon.** The app gets its own icon in the palette (the round badge with a small heart),
  including a themed (monochrome) layer. Android does not let an app replace its icon with any
  picture, so the settings offer to pin a home screen shortcut with an own picture instead, framed
  like a photo. The picture is not stored by the app and never part of the repository.
- **GIFs.** Animated GIFs are cut and framed like videos and render at the playlist's motion setting.
  The platform's GIF player (`android.graphics.Movie`, deprecated but present) is used because it can
  draw any point in time; the newer drawable only plays in real time. A GIF picture that does not
  change fills several clip frames, like a slow video. Still GIFs stay photos.

## Consequences

- New permissions: `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_CONNECTED_DEVICE`.
  Still no `INTERNET`.
- Database version 3 (automatic migration): edge fill per item, cover and colour per playlist.
- Whether the badge reports a battery level is to be checked on the device; the earlier check from a
  PC returned no data.
- On some launchers a pinned shortcut shows a small app badge in its corner.
