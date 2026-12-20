# 0010: Preview of a whole playlist

Status: accepted (2026-12-20)

## Context

The editors show one photo or video at a time. How the whole playlist looks on the badge, with its order, its display
times and the chosen motion setting, could only be seen after sending it.

## Decision

- **A page of its own**, opened by the play symbol on the cover of the playlist's page. It has the round screen at about
  its real size, a position to drag, "Von vorn", play and pause, and the motion setting.
- **It plays the real clip.** The app makes the same AVI file as for the badge and shows its JPEG frames. So the frame
  rate, the sharpness, the edges and the size are exact, and there is no second way of drawing that could differ.
- **The motion setting is the playlist's own**, shown in a second place. Changing it makes the clip again and goes on at
  the same position. The last four clips are kept in the cache, so changing back is instant.
- **The cover grows into the round screen** and shrinks back when the page closes. The preview page does this alone: it
  gets the place of the cover and starts there. The rest of the navigation stays without transitions.

## Considered and not done

- **Opening in place on the playlist's page.** Open, the preview would cover most of the screen anyway, the list below
  would jump, and the back gesture would have two meanings.
- **Always playing at the top of the playlist's page.** It needs battery and pushes the list down.
- **Putting the preview together from photos and video players.** It would start faster, but not show what the badge
  shows.
- **Sending the clip of the preview.** It would save a few seconds of an upload that takes minutes.

## Consequences

- The first start takes as long as making the clip: on six real playlists at most 3.3 seconds, longer for long videos
  with "Schnell" (about 11 seconds for 35 seconds). A ring shows the progress.
- Up to four clips lie in the app's cache; they are deleted when the app starts.
- Progress while making a clip now counts frames instead of items, also for uploads, and cancelling stops within a frame.
