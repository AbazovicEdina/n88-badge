# 0006: Folders, the badge as a check list, and quieter settings

Status: accepted (2026-12-16)

## Context

After using the build from [0005](0005-sending-several-playlists-and-more-paper.md) the user found:

- it was unclear whether "Aufs Badge" deletes anything on the badge, and there was no way to take a
  playlist off the badge from that list;
- with many playlists prepared ahead of time, search and some kind of grouping would help;
- the badge settings (name, menu language, connecting another badge) are used about once, yet sat
  in the middle of the settings;
- the chosen washi tape pattern was hard to see, and its colour could not be changed.

For each point she was shown two or three mockups and picked one. Other points from the same
review (navigation, the playlist menu, scroll hints, a written design system) are still open.

## Decision

- **Folders as chips.** A playlist can be in one folder or none. A row of chips under the start
  screen's badge note shows "Alle", each folder and "+ Ordner"; a long press on a folder renames or
  deletes it. Deleting a folder keeps its playlists (they move to "Alle"). A new playlist goes into
  the folder that is open. In a playlist, "In Ordner" in the menu moves it.
- **Search.** A search icon next to the settings opens a field in place of the title; it filters the
  list by name, inside the chosen folder.
- **Checked = on the badge.** "Aufs Badge" lists every playlist with a box. The boxes start as the
  badge is now: what is on it is ticked. Ticking puts a playlist on, unticking takes its clip off, a
  changed one that stays ticked is updated. Clips the app did not make are listed apart under
  "Andere Clips", ticked (they stay) until unticked. Each row says what will happen. One button,
  "Badge aktualisieren", does all of it in one connection: deletes first, then sends. Removing
  clips the app did not make asks once more, since the app cannot bring them back.
- **Space.** The space card counts what is sent against what is freed. The size of clips the app
  did not make is unknown, so freeing them does not count as space gained.
- **Settings.** Most used first: "Aussehen" (light or dark in a small dialog, accent colour, washi
  tape), then the own app icon, then a single "Badge" row at the end that opens its own page with the
  name, the menu language and, at the bottom and apart, "Anderes Badge verbinden".
- **Washi tape.** Its own page with a taped note as a live preview, three pattern tiles (the chosen
  one framed with a check mark) and six colours (Salbei, Sand, Rosé, Pflaume, Himmel, Butter). The
  tape stays see-through.

## Consequences

- Database version 6: table `folders` and `playlists.folderId` (nullable, no foreign key; deleting a
  folder clears it in one transaction). Automatic migration from 5.
- The upload service takes a list of clip names to delete as well as playlists to send; a run may
  only delete.
- `SyncPlan` holds the rules of the check list and is tested without a device.
