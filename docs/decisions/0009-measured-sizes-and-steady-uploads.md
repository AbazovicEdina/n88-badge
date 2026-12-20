# 0009: Measured sizes, room for everything first, and a limit for frames

Status: accepted (2026-12-20)

## Context

Sending several playlists to the badge for the first time in daily use showed these problems:

- The app said that everything fits, but the last clip was about 1 MB too large, after minutes of sending. The
  estimate used one fixed frame size per motion setting; real videos needed up to 60 % more.
- The badge ended the connection after about 10 seconds of silence, while the app asked which clip may go.
- Nothing asked for the badge's button. Making the clips takes a while, and the badge may have stopped accepting
  connections by then. The app kept showing "Clip erstellen" while it was already searching.
- One clip showed a short sideways fault on the badge. The clip on the phone was correct, and the transfer was confirmed.

## Decision

- **Sizes are measured.** For every photo, GIF and video the app makes up to 24 frames like the clip does and notes
  their mean size for each motion setting (table `frame_sizes`, 3 % on top for anything that moves). This runs once
  per item and again when its part or framing changes. Until then the usual size counts.
- **Room for all clips is checked before the first transfer**, with the real sizes of the finished clips. Older clips
  that get replaced count as free. If it is not enough, the app asks then, and not halfway through. While it asks, it
  keeps the connection alive.
- **No frame is larger than 32,000 bytes.** The JPEG quality of a frame that would be larger goes down in small steps.
  Frames of up to 36 KB are known to play; the clip with the fault had frames of up to 47 KB. That they are the cause
  is likely but not proven.
- **The app asks for the button** as soon as it searches: on the screen, with a short vibration while the upload is
  open, else with a notification. It repeats this twice and searches for two minutes instead of one.
- **A single photo has no display time.** It stays on the screen, so it is stored twice and not per second.
- **Picture edges** offer the blurred copy, black, white and an own colour. The palette of the app has nothing to do
  with what is on the badge.
- **The video editor** can pause, go on and start again. Its blurred edge moves with the video, like on the badge.

## Consequences

- On five real playlists the measured size was between 2 % too small and 7 % too large.
- Measuring takes up to about 3 seconds per video, in the background.
- Very detailed pictures lose a little quality on "Ruhig".
- Clips sent before this change keep their large frames until they are sent again.
