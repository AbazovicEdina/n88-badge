# 0008: Own colours, a picture for the badge, and a floating button

Status: accepted (2026-12-19), final since 2026-12-20 like [0007](0007-tickets-without-tabs.md).

## Context

After trying the ticket layout, a list of changes came back. Some take parts of the second direction, *Seongsu
Album*, into the first one.

## Decision

- **The start screen** has one floating button, "Neue Playlist". Sending is the filled icon in the header.
- **Folder chips stay in one line** and end with a thin line and a plus. This replaces the two lines of 0007; the plus
  and the chosen folder are still always visible. Where a name would get too short, "Mehr" shrinks to an arrow.
- **Every colour can be mixed**: a field for strength and brightness, a bar for the hue, and the colour code.
  A colour setting is one number: 0 and above is a preset, below 0 is an own colour. Stored values stay valid.
- **The accent looks in the settings as it looks in use**, in light and dark. Text on it is chosen by contrast, or
  fixed to white or black.
- **Badge picture**: a night view of Seoul (own drawing) by default, the cover of what is on the badge, or an own
  picture. It is only shown in the app and never sent.
- **Cards and notes are warm off-white**, the notes have the same corners all round, and tape is only on paper, never
  on a circle that stands for the badge.
- **The storage bar is always visible**, also at 0.
- **The playlist page** shows the folder next to the cover; tapping it moves the playlist. "3 Teile" became
  "2 Fotos · 1 Video".

## Considered and not done

- **Motion for each video.** The badge plays a clip at one frame rate, and repeating a frame by reference does not
  work (see the [media notes](../protocol/n88-ble-protocol.md)). One fast video would force the whole clip to the fast rate, and calm
  videos would store every picture two or three times: more space, the same look. Motion stays a setting of the
  playlist; with several videos a hint says that it applies to all.
- **Drag handles on the left.** Sensible for scrolling with the right thumb, but not decided yet.

## Consequences

- An own accent can be hard to read with a fixed text colour. The settings say so and do not forbid it.
- Dialogs set their own width. With the platform's width, a dialog with a text field kept redrawing without end on
  some screen widths.
