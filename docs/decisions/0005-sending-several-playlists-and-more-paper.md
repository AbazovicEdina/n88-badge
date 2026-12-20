# 0005: Sending several playlists, own cover pictures and more paper

Status: accepted (2026-12-15)

## Context

After using the build from [0004](0004-personal-touches-and-background-upload.md) the user asked for:

- only replacing playlists on the badge that changed, choosing which playlists to send, and still
  updating a single playlist;
- a cover that is simply a picture kept by the app, by default as before, but adjustable (also a
  chosen moment of a video);
- smoother reordering, removing several items at once, and an editor preview that stays visible
  while zooming;
- more personality on the start screen and more washi tape;
- a review of the whole app.

She decided each point separately. The review led to four more points (missing media, undo, copying a
playlist, scrolling while dragging); she chose all of them.

## Decision

- **Knowing what changed.** When a clip is sent, the app stores a fingerprint of what it was made
  from: the motion setting and each item with its framing and timing, in order. Name, colour and
  cover are not part of it. A playlist is then *new*, *current* or *changed*. Clips sent before
  this version have no fingerprint and count as changed once.
- **Sending several playlists.** The start screen has "Aufs Badge" next to "Neue Playlist". It opens
  a list with check boxes; new and changed playlists are ticked, current ones are not. All clips are
  made on the phone first, then sent in one connection. Each sent clip replaces only the older clip
  of its own playlist; when space is short the app asks which clip may go, never offering one sent in
  the same run. A clip that was sent stays marked even when a later one fails; "Nochmal" sends only
  what is missing.
- **One playlist.** The playlist's button says "Aufs Badge", "Auf dem Badge aktualisieren" or, when
  nothing changed, offers "Nochmal senden" below a short note.
- **Cover picture.** The cover is a small JPEG in the app's own files (`files/covers`), never sent
  anywhere. It comes from any gallery picture (framed like a photo) or from what an editor shows,
  for videos and GIFs at the moment playback was paused. Without one, the first item is shown.
- **Editors.** The preview and its buttons stay at the top; only the settings below scroll.
- **Several items.** A long press or "Auswählen" starts choosing items, with "Alle" and "Keine".
- **Undo instead of asking.** Removing items or a playlist happens at once, with "Rückgängig" in a
  message for a while. Read access to the photos and videos ends only when the message is gone (or at
  the next start of the app, if it was closed before).
- **Missing media.** Items whose photo or video cannot be opened any more are marked, can be removed
  together, and stop the upload with a clear message before anything is sent.
- **Copy.** A playlist can be copied with its items, framing, look and cover; the copy is not on the
  badge.
- **More paper.** Under the start screen's title a taped, slightly tilted note says, in handwriting,
  the badge's name, what is on it, free space and battery. Pieces of tape also hold the ticket
  covers, the editor previews and the badge card, and the empty screens are taped notes. This
  widens the "sparing" decoration of the chosen design on purpose.
- **Badge name.** The name stays in the app (tab, note, badge screen). It is not written to the
  badge: renaming the device is not a command this app understands well enough to send.

## Consequences

- Database version 5 (`clipFingerprint`); version 4 replaced the cover item by `coverAt`.
- A run with several playlists needs the badge's pairing screen only while sending, after all clips
  are made.
- Editors show less of the picture than before (about two thirds of the width) to keep the settings
  reachable.
