# 0003: Flow after the first test on the badge

Status: accepted (2026-12-15)

## Context

The first test of the real app on the badge worked: pairing, reading the clip list, deleting and
uploading. It also showed three problems:

- The screens felt cramped and the system font looked plain.
- The badge filled up quickly. Each video frame is a full JPEG (about 16.5 KB), so a 5 s video at
  12 fps needs about 1 MB. Next to videos, each second of a photo is stored as frames too, so a 10 s
  photo in a mixed playlist needed about 2 MB.
- An upload of 3.9 MB took 3.6 minutes (about 18 KB/s), with no hint how long it would take.

## Decision

The navigation from [0002](0002-screens-and-flow.md) stays (two tabs, gear for settings). Within it:

- **First start.** A welcome screen explains the app in one sentence and connects the badge.
  "Später" skips it. It disappears once a badge is paired.
- **Start screen.** A badge strip on top shows the free space and the number of clips, and leads to
  the badge tab.
- **New playlist.** It starts with the media picker. The playlist is only created when something was
  picked.
- **Playlist.** Each item shows its length and, next to videos, its size. A space card compares the
  estimated size with the free space on the badge, including this playlist's older clip, which the
  upload replaces. It also says how long the transfer takes. In mixed playlists it offers to shorten
  all photos to 3 s.
- **Video editor.** It chooses the part of a video (start and end) and frames it like a photo. The
  size of the part is shown while dragging.
- **Space.**
  - New photos in playlists with videos start at 3 s instead of 10 s.
  - Frame corners outside the round screen are replaced by a blurred copy, blended in softly. This
    saves about 5 to 15 % per frame with no visible change.
  - A hard black edge was tested and rejected: on calm pictures it made the frames larger.
- **Badge connection.**
  - A card above the buttons shows each step. While searching, a pulsing badge asks for the button
    press.
  - During uploads the card shows the time left.
  - The app asks Android for a shorter connection interval. This is a standard request, not a badge
    command.
  - Reconnects wait 1.5 s after the last disconnect. A quick second connection got a half-closed
    link from Android.
- **Space question.** When space is short, the dialog says how much is missing and shows the size of
  clips from the app.
- **Type and spacing.**
  - Fonts: Fraunces for titles, DM Sans for text, Caveat for the one handwritten note. All three use
    the SIL Open Font License 1.1, are bundled in the app and need no download.
  - Spacing: 24 dp screen edges, 56 dp buttons, larger rows and cards.
- **Stored state.** The last known free space and clip list, the clip sizes and the measured upload
  speed are kept on the phone, so the screens can show them before the next connection.

## Consequences

- Room schema version 2: an automatic migration adds `clipBytes` to playlists.
- Clips from other apps have no known size. The space dialog shows sizes only for clips from this
  app.
