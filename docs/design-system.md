# Design system

How the app looks and why. The code is the source of truth for values; this page explains the roles and the
rules that the code cannot show. Background: [ADR 0007](decisions/0007-tickets-without-tabs.md) and
[ADR 0008](decisions/0008-own-colours-and-badge-picture.md).

**Mood:** calm, creative, a little playful. Paper and tickets carry the idea; everything else stays quiet.

## Where things are

| What | File (in `app/src/main/kotlin/dev/n88badge/app/ui/`) |
|------|------|
| Colours, type, shapes, spacing | `theme/Theme.kt` |
| Header, bottom area, scrolling | `Screen.kt` |
| Buttons, rows, cards, menus, dialogs | `Components.kt` |
| Ticket, status on the badge | `Ticket.kt` |
| Tape, taped note, handwriting | `Tape.kt` |
| Covers and thumbnails | `Covers.kt` |
| Picture of the badge | `BadgePicture.kt` |
| Mixing a colour | `ColorPicker.kt` |
| Icons | `AppIcons.kt` |

Screens use these parts and do not set their own colours, text sizes or corner radii.

## Colour

Five colours: dark green `#33483D`, sage `#789487`, sand `#D6C9B6`, off-white `#F5F1E8`, plum `#633B54`.
Brown `#6B6258` is added for secondary text. The dark theme has its own steps of the same colours.

| Role | Light | Dark | Use |
|------|-------|------|-----|
| Paper | off-white | `#151C18` | background |
| Text | dark green | `#E9E4DA` | names, titles |
| Secondary text | brown | `#9AA89F` | facts and hints |
| Action | dark green | `#82A893` | main button, chosen chip, check mark; follows the accent colour |
| Change | plum | `#D9A9C6` | something changes or goes, outlined buttons, adding a folder |
| Card and note | `#FBF8F1` | `#1E2621`, notes `#2E3832` | cards, tickets, taped notes, dialogs |
| Track | `#EAE3D6` | `#3B4640` | behind segments, disabled buttons |
| Groove | sand | `#5A6B61` | the empty part of the storage bar |
| Kraft | sand | `#484B43` | ticket stub |
| Line | sand | `#34423A` | dividers, decoration only |

Rules:

- **Contrast.** Text reaches at least 4.5:1 on its background in both themes (lowest: brown on a track, 4.7:1);
  only disabled buttons may go below. Borders that carry meaning, such as an empty check box, use brown or the muted night colour, never sand.
- **Colour is never alone.** A state always has words or a symbol too: "Geändert" with a pencil, a check mark on
  what is chosen.
- **The accent can be any colour.** The three presets have their own step for the dark theme, and the settings show
  the step that is in use; a mixed colour is used exactly as chosen in both. Where the accent is text or an icon on
  paper, it is moved towards the text colour until it reaches 4.5:1. Filled areas that hardly stand out from the paper
  get an edge of 3:1.
- **Text on the accent** is white or black, whichever reads better, unless the user fixes one of them. If the fixed
  one is hard to read on the chosen colour, the settings say so.
- **Every choice of colour ends with the rainbow circle** "Eigene Farbe": playlist, accent, tape, picture edge.
  The circles share one line, or even lines where they do not fit.
- **Picture edges** offer blurred, black and white, not the palette: they belong to the picture on the badge, not to
  the app.

## Type

Fraunces for titles, DM Sans for everything that is read or tapped, Caveat for handwriting.

| Style | Size / line | Use |
|-------|-------------|-----|
| `displaySmall` | 40 / 46 | greeting |
| `headlineLarge` | 35 / 40 | start screen title |
| `headlineMedium` | 28 / 32 | other screen titles |
| `titleLarge` | 21 / 24 | sections, ticket names, dialogs |
| `bodyLarge` | 16 / 22 | rows, menus |
| `labelLarge` | 16 / 20 | buttons |
| `bodyMedium` | 14 / 20 | facts, hints |
| `labelMedium` | 14 / 20 | status, chosen chips |

- Nothing is smaller than 14 sp. Sizes follow the phone's font size.
- Handwriting is only for the badge's name on the taped note and for short personal notes (empty lists,
  "Fertig!"). Never for buttons, instructions or anything that has to be read to go on.

## Space and shape

- Spacing sits on a grid of 4: screen edge 16, sections 24, items 12, inside cards 16.
- Corners: tickets 16, buttons and taped notes 18, cards 20, dialogs 28. All corners of one part are the same.
- Titles, hints, rows and the first circle of a colour row start at the same left edge. Icons at the end of a row
  without a card sit under the icons of the header.
- Touch targets are at least 48 dp; main buttons are 54 dp high.

## Parts

- **Screen.** A header, one scrolling area, and a bottom area for the main action. The header and the bottom area
  stay in place. Messages appear above the bottom area, not over it.
- **Scrolling** shows as a thin bar at the right edge for as long as there is more to see.
- **Buttons.** One filled button per screen. Anything else next to it is outlined in plum or plain text. The start
  screen is the exception: "Neue Playlist" floats at the bottom right, and sending is the filled icon in the header.
- **Ticket.** A playlist: the stub with the cover in its colour, two punched notches, a dashed line, the name, number
  of photos and videos, length, and whether it is on the badge.
- **Taped note.** At most one per group, straight, with torn tape on top. The tape follows the chosen pattern and
  colour. Tape holds paper only: never on a circle that stands for the screen of the badge.
- **Picture of the badge.** A round picture that stands for the badge in the app: a night view of Seoul, the cover of
  what is on it, or an own picture. Where the app shows the device itself (pairing), its screen is white.
- **Asking for the button.** Whenever the app searches for the badge, the pulsing badge and "Drück am Badge kurz die
  Bluetooth-Taste" are on the screen. If another app is open, a notification says the same.
- **Choice inside a list.** A question about one row is a segmented control right below it, starting where the cover
  starts, and only there while it matters ("Neue Version" or "Alte behalten").
- **Back to the middle.** Next to a framing preview a small round button centres the picture. It is there only while the
  picture is off centre, so it also tells that it is.
- **Playing.** "Von vorn" and play or pause are the same two buttons wherever something plays. Nothing plays unasked: the
  play symbol on a cover says that it can.
- **Storage bar.** Always there, also at 0 and with nothing chosen, so it does not come and go.
- **Folder chips.** One line. A thin line and a plus close it and are always visible; folders that do not fit are
  behind "Mehr" (only an arrow on narrow screens), which lists all of them. The chosen folder is always visible.
- **Rows** are separated by lines, not put into boxes. Cards are for settings that belong together.
- **Menus** have an icon and a word per entry, with deleting last, apart and in plum.
- **Icons** come from `AppIcons`, one rounded style. An icon without a word needs a description for TalkBack.

## Words

German, short, spoken to directly ("du"). Say what will happen ("Wird gelöscht"), not how it works. Units are
written out as "Sek.", "Min." and "MB".

## Checking a change

```sh
./gradlew :app:testDebugUnitTest -Pscreens --tests "*ScreensTest*"
```

draws every screen in light and dark, preset and own accent colours, four widths and text sizes, and all upload states
into `app/build/screens`.
