# 0007: Tickets without tabs, and one design system

Status: accepted (2026-12-19), final since 2026-12-20: the start screen stays a list, *Seongsu Album* is not built.

## Context

[0006](0006-folders-sync-list-and-settings.md) left several points open: the tabs at the bottom, the playlist menu,
how to see that a screen scrolls, icons on the main buttons, small text, weak contrast and uneven alignment. Earlier
mockups for these did not convince. A new draft with two complete directions did: *Seoul Station* (playlists as
tickets in a list) and *Seongsu Album* (playlists as pictures in a grid). Both share colours, type and parts.

The draft did not know every function of the app, so it was taken for its look, not as a list of features. The folder
chips also had a weakness of their own: with many folders, "+ Ordner" slid out of sight.

## Decision

Seoul Station is built first.

- **No tabs.** The start screen is the playlists. The taped note at the top shows the badge and opens its page. The
  gear stays in the header.
- **Tickets** show the cover, name, parts and length, and the state on the badge. Sizes moved to the playlist and to
  the check list, where they matter.
- **Main buttons have icons**: plus for "Neue Playlist", upload for "Aufs Badge".
- **Folder chips wrap** to two lines. "+ Ordner" is always the last one and always visible. Folders that do not fit
  are behind "Mehr", a list of all folders that also has "Neuer Ordner" in a fixed place. The chosen folder is always
  among the visible ones.
- **Scrolling** shows as a thin bar at the side instead of faded edges.
- **The playlist menu** is wider, has icons, and the page behind it is dimmed.
- **Light, dark or system** is chosen directly in the settings, without a dialog.
- **One system** for colours, type, spacing and parts, written down in [design-system.md](../design-system.md).
  Nothing is smaller than 14 sp, and text reaches a contrast of 4.5:1.

Kept on purpose, although the draft shows it differently:

- Deleting a playlist can be undone for a moment, with no question before (0005).
- Handwriting also stays on the short personal notes, not only on the badge's name.
- The space bar shows how much of the available room the new clips need. The badge reports free space only, so "used
  of total" cannot be shown.

## Consequences

- Moving between screens is one stack. Going back restores the scroll position and the open folder.
- The badge page takes one tap from the start screen, as before.
- The start screen is the only part that would change much for *Seongsu Album*: the ticket would become a picture tile
  and the list a grid. Colours, type, parts and the other screens could stay.
- There is no switch between the two directions in the app.
- Icons are drawn from shapes of the Material Icons (Apache License 2.0); the large icon library is not included.
