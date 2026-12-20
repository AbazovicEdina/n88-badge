# 0011: Keeping the older version on the badge

Status: accepted (2026-12-20)

## Context

In the upload list a check mark means "on the badge". A changed playlist could only be checked, which sent the new
version, or unchecked, which deleted the clip. Keeping the clip as it is while sending something else was not possible
there, and a small change could not be taken back.

## Decision

Two ways, because there are two reasons:

- **"Neue Version" or "Alte behalten" in the upload list.** Every changed playlist with a check mark asks this right
  below its row; "Neue Version" is chosen to begin with. With "Alte behalten" the clip is neither sent nor deleted, and
  its real size counts. The choice is stored with the fingerprint of the changed playlist, so it holds until the playlist
  changes again.
- **"Änderungen verwerfen" in the menu of a changed playlist.** Order, parts, framing, times and motion go back to what
  is on the badge. Name, colour, cover and folder stay, because they are not on the badge. It happens at once, with
  "Rückgängig", like deleting.

For this the app stores what a clip was made from: a copy of the items (`sent_items`) and the motion setting. It is
written when the clip has arrived, from the playlist as it was rendered, and deleted with the mark "on the badge".

## Considered and not done

- **A third state of the check mark.** Hard to understand and to see.
- **Only copies of playlists.** Helps only who thinks of it before changing something.
- **Asking before sending.** One more dialog for everyone, also when nothing is unclear.
- **Reading the old version back from the badge.** The clip has no originals in it, and reading takes as long as sending.

## Consequences

- Clips sent before this version have no stored items. When the app starts, it adds them for playlists that did not
  change since; a playlist that was already changed can be discarded only after it was sent again.
- The app keeps its access to photos and videos the older version uses. If one was deleted from the gallery, it comes
  back as "missing".
- A playlist that was emptied keeps its clip until it is unchecked, and can be brought back the same way.
- Database version 8. The update only adds two columns and a table; a test checks it with a database of version 7.
