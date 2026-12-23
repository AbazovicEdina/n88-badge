# Changelog

All notable changes to this project are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html). Every release gets a matching Git tag
(`vMAJOR.MINOR.PATCH`) and an Android `versionCode` that always increases.

## [Unreleased]

## [1.1.0] - 2026-12-23

### Added

- Gifts: playlists packed as one file (`.n88`) with an optional card ("Von", "Nachricht"), sent with any app the
  user picks through Android's share sheet. The file holds the finished clips as the badge plays them, not the
  original photos. Sending is a switch in the settings and starts off; receiving always works, by opening the
  file from a messenger or under "Einstellungen › Geschenk öffnen".
- A received gift stays wrapped ("Überraschung 1" with a gift box) until it is on the badge or unwrapped in the
  app, lands in the folder "Geschenke", and opening the same file again adds nothing.
- Database version 9 for gifts; playlists from earlier versions stay as they are.
- Three short cards on the first start explain the badge: it plays without the phone, the Bluetooth button opens
  the pairing screen for sending, and it must not be pressed until sending is done. The settings explain it in full
  under "So funktioniert das Badge": one clip per playlist, the short connection, the QR code after sending and
  deleting.
- Pairing ends with a clear result: "gekoppelt" (and that the badge disconnecting right after is normal), or
  "nicht gefunden" with what to check and a button to try again.
- "Alle Clips löschen" on the badge page removes every clip, also those of other phones and those the app has not
  listed yet, in one connection.

### Changed

- While the badge is connected, the app asks not to press its button until it is done. When the badge ends the
  connection in the middle (its pairing screen was left), the app says so instead of a general error.
- When space runs short while sending, only this phone's clips are offered to make room. Clips of other phones
  go only when they are unchecked in the upload list or deleted on the badge page.
- After each delete the app also checks that the badge reports more free space; if not, it deletes nothing more
  and says so, so it can never ask for one clip after the other.
- Clips on the badge that came from another phone are now called "nicht von diesem Handy" instead of
  "nicht aus der App", and the question before deleting them says that someone may have put them there for you.

### Fixed

- A gift opened from WhatsApp started a second copy of the app inside WhatsApp; it now opens in the app itself.
- Pairing showed nothing during its first search for a badge (up to a minute); the card that asks for the
  Bluetooth button now appears right away, on the first start as well as under "Anderes Badge verbinden".

### Security

- Every clip in a gift is checked frame by frame and rebuilt by the app before it is kept, so only frames the
  badge is known to play, in the app's own file layout, can reach the badge. Size, count and text limits apply,
  and names inside the file are never used as paths. The clip reader now checks every offset against the file.

## [1.0.0] - 2026-12-20

### Added

- Repository setup: `.gitignore` that blocks private reference material, signing keys and build output; `.gitattributes`.
- Independent BLE protocol notes for the N88 badge (connection, handshake, file transfer, media format).
- Feasibility notes for automatic playlists.
- Protocol notes from own hardware tests: deleting files, several uploads in one session, when the badge
  accepts a connection, and which functions it reports.
- Media notes from own hardware tests: very low frame rates work; frame reuse, empty frames and 4:4:4
  JPEG do not; photo quality default.
- ADR 0001: proposed technology stack.
- Gradle project with the modules `core/protocol`, `core/media`, `core/badge` and `app`, a Gradle
  wrapper with checksum and pinned versions.
- Protocol code: control channel, RCSP framing, E1 handshake and file transfer, with test vectors.
- Media code: photo and video conversion to badge clips on the phone (crop, zoom, trim, rotation, HDR to
  SDR), AVI writer and JPEG checks, with synthetic test clips.
- App shell with the chosen visual direction ("stationery, sparing"), light and dark.
- ADR 0002: screens and flow.
- Playlists stored on the phone (Room, schema in `app/schemas`), settings with DataStore.
- Screens: playlists as tickets, playlist with photo picker, drag to reorder, rename, delete and the
  motion setting; photo editor with move, zoom and display time; settings with light and dark mode.
- Clip size estimate before rendering.
- Badge connection: pairing by Bluetooth scan, one short session per action (only the connection is
  retried, never a delete or upload), checked deletes, badge screen with free space, clips, delete and
  menu language.
- Upload: the playlist is rendered on the phone and sent to the badge; an older version of the same
  playlist is replaced, and when space is short the app asks which clip may go.
- Flow after the first badge test (ADR 0003): welcome screen, badge strip on the start screen, new
  playlists start with the picker, space card with transfer time, video editor (part and framing).
- Fonts Fraunces, DM Sans and Caveat (SIL OFL 1.1, bundled); more spacing throughout.
- Smaller clips: softened corners outside the round screen; photos next to videos start at 3 s.
- Faster and steadier connection: shorter connection interval, pause before reconnecting.
- Personal touches and background upload (ADR 0004): zoom out to 0.5× with a blurred, black or palette
  edge; video preview plays the chosen part; uploads continue in a foreground service with progress
  and "done" notifications; cover picture per playlist; ticket colour, accent colour, badge name and
  washi tape pattern; badge settings moved to the settings screen; battery level with a low battery
  hint; app icon, and a home screen shortcut with an own picture; animated GIFs as moving clips.
- Sending several playlists at once (ADR 0005): the app knows which playlists are new, changed or
  current on the badge, ticks the new and changed ones, and sends all chosen clips in one connection.
- Cover pictures are stored by the app (a small copy, never uploaded): any gallery picture, or the
  frame a photo, video or GIF shows in its editor; "reset" goes back to the first item.
- Choose several items of a playlist (long press or "Auswählen") and remove them together; removing
  items or playlists can be undone for a moment.
- Copy a playlist.
- Items whose photo or video is gone from the gallery are marked and can be removed together.
- Editors keep the preview at the top while the settings below scroll.
- A taped note with the badge's name and state on the start screen; more washi tape.
- Folders and search for playlists (ADR 0006): folders as chips on the start screen, "In Ordner" in a
  playlist's menu, a search field that filters by name.
- "Aufs Badge" is a check list of what should be on the badge: unticking takes a clip off, clips the app
  did not make are listed apart, and all changes happen in one connection.
- Settings ordered by use; the badge has its own page at the end. Washi tape has its own page with a
  preview, pattern tiles and six colours.
- Design system (`docs/design-system.md`): one set of colours, type sizes, spacing and parts for all screens,
  and one icon style.
- A list of all folders with the number of playlists in each, for when there are more than fit on the start
  screen.
- Own colours (ADR 0008): playlist, accent, tape and picture edge can be mixed freely or typed as a colour code.
- Text on the accent colour: automatic, white or black.
- A picture for the badge in the app: a night view of Seoul, the cover of what is on it, or an own picture.
- The playlist page shows the folder; tapping it moves the playlist.
- Asking for the badge's button while the app searches for it: on the screen, by vibration, or by notification.
- Changed playlists (ADR 0011): "Neue Version" or "Alte behalten" in the upload list, and "Änderungen verwerfen" in the
  menu of the playlist, with "Rückgängig".
- Preview of a whole playlist (ADR 0010): the play symbol on the cover opens the real clip on a round screen, with
  position, pause and the motion setting.
- "Zentrieren" next to the round preview puts a moved picture back in the middle.
- "Von vorn" in the video editor; the blurred edge of a playing video moves along in the preview.
- Signed release builds (the key stays outside the repository) and `tools/build-release.sh`, which checks the result.
- Privacy statement, security notes, release and verification steps, a prompt for an independent review, and a download link
  with German instructions on the project page.
- "Datenschutz" in the settings: where pictures go, what the app does not have, its permissions and a link to the full text.
- No request for a newer emoji font to Google Play services, which a library makes after the start.

### Changed

- Less memory: opening a large GIF needs a quarter of what it did, the GIF editor reuses its pictures, and lists keep
  their small pictures only as large as they are shown.
- Photos, GIFs and videos are much cleaner on the badge, at the same size: edges have no stairs and thin lines stay whole.
  Clips that are already on the badge get this when they are sent again.
- The welcome screen shows Seoul at night across the full width, and its text and steps share one left edge.
- New look (ADR 0007): playlists as punched tickets, icons on the main buttons, the badge page opens from the
  taped note, no tabs at the bottom.
- Folder chips stay in one line; the plus for a new folder stays visible however many folders there are.
- "Neue Playlist" floats at the bottom right of the start screen, and sending is a filled icon in the header.
- Cards, notes and dialogs are warm off-white; notes have the same corners all round; tape is only on paper, not on
  circles that stand for the badge.
- The storage bar is always visible, also at 0.
- Playlists say how many photos and videos they have.
- The accent colours of the dark theme are easier to tell apart, and the settings show them as they look in use.
- No text is smaller than 14 sp, and all text reaches a contrast of 4.5:1.
- A thin bar shows that a screen scrolls. The playlist menu is wider and has icons.
- Light, dark or system is chosen directly in the settings.
- Going back keeps the scroll position and the open folder.
- Sizes are measured for every photo and video instead of guessed (ADR 0009).
- Before the first transfer the app checks that all chosen clips fit.
- The progress of "Clip erstellen" counts frames, so it also moves during one long video.
- A single photo has no display time and takes only the room of a still picture.
- Picture edges: blurred, black, white or an own colour, without the colours of the app.

### Fixed

- Pairing steps: each number and its text share one middle, and the circle grows with the text.
- Pausing a video and playing it again goes on where it stopped.
- A paused video can be moved and zoomed in its editor.
- No frame is larger than 32,000 bytes; larger ones probably caused a short picture fault on the badge.
- The badge no longer ends the connection while the app asks which clip may go.
- Colour rows fit on one line on common phone widths.
- A playlist shows one value for the room on the badge, with the older clip it replaces counted in.
- Pictures the gallery has no thumbnail for are shown from the picture itself.
- Dialogs with a text field no longer redraw without end on some screen widths.
- Pairing hints match the badge: it may show its QR code or its pairing screen.
- Values like "≈ 10 s" no longer break across lines; scroll hints no longer cover content.
- Dragging items to a new place no longer stutters: rows keep their identity while they move, and
  thumbnails stay in memory. Long playlists scroll along while an item is dragged to the edge.
