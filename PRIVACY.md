# Privacy

## Kurz auf Deutsch

- Deine Fotos, Videos und Playlists bleiben auf deinem Handy. Nur fertige Clips gehen per Bluetooth an dein Badge.
- Die App hat keinen Internetzugang: kein Konto, keine Werbung, keine Statistik, keine Fehlerberichte.
- Sie sieht nur Bilder und Videos, die du selbst auswählst, nicht die ganze Galerie.
- Geschenke: Playlists kannst du als Datei verschicken, mit einer App deiner Wahl, z. B. WhatsApp. Darin sind nur die
  fertigen Clips, ihre Namen und deine Karte. Die N88-App selbst schickt nichts ins Internet.
- Löschst du die App, sind ihre Daten weg. Deine Fotos bleiben, und die Clips bleiben auf dem Badge, bis du sie dort löschst.

## What the app stores on the phone

Everything is in the app's private storage, which other apps cannot read.

| Data | Why |
|---|---|
| Playlists: names, order, crop, times, folders, and links to the chosen photos and videos | To build the clips. The originals stay where they are and are not copied |
| Small copies of cover pictures, a picture for the badge, a picture for a shortcut | To show them in the app |
| Finished clips for the preview (the last four) and the clip that is being sent | To show or send them; older ones are removed automatically |
| The paired badge's Bluetooth address, its name, battery level, free space and file list | To find it again and to show its state |
| Look of the app, badge language, measured upload speed | Settings |
| Gifts that arrived: their finished clips, names, sender and note; a counter that numbers wrapped gifts | To show them and send them to the badge |
| The sender name you last wrote on a gift, whether sending gifts is turned on | Settings |
| The last packed gift file | So the app you picked can read it; it is replaced by the next gift and is in the cache, which Android may clear |

Release builds write no log. Development builds keep a protocol log in the same private storage and send it nowhere.

## What goes to the badge

Only the finished clips, a fixed number that identifies the app (the same for everyone), and the language for the badge's
menus. Pictures are drawn again for the clip, so they carry no location or camera data. The file name of a
clip contains the time of its upload. **The connection to the badge is not encrypted**; this is how the badge works. Someone
nearby with special equipment could record a transfer, and whoever holds the badge can see its clips.

## Gifts

A gift is one file that the app packs and Android's share sheet hands to an app **you** pick, such as a messenger, mail
or Quick Share. That app sends it, under its own privacy rules; this app still has no internet access. The file holds
the finished clips as the badge plays them, their names, a cover picture if you chose one, the optional sender name and
note, and a random number that tells the receiving app whether it has seen this gift before. It holds no original
photos or videos, no location or camera data and nothing about the phone.

When a gift arrives, the app reads the file once and keeps only its playlists; the file itself stays where it was, for
example in the messenger. Every clip is checked frame by frame and rebuilt before it is kept, and anything unexpected
in the file means the whole gift is turned away. Sending gifts is off until it is turned on in the settings.

## Permissions

| Permission | Used for |
|---|---|
| Nearby devices (`BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`) | Finding the badge and sending clips. Declared as never used for location |
| Notifications (`POST_NOTIFICATIONS`) | Progress of an upload, and the reminder to press the badge's button. Optional |
| Foreground service (`FOREGROUND_SERVICE`, `…_CONNECTED_DEVICE`) | Finishing an upload after you leave the app |
| Vibration (`VIBRATE`) | The same reminder while the app is open |

There is **no** permission for the internet, location, camera, microphone, contacts or all photos. Photos and videos come
from Android's photo picker. `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` in the installed app is added by an Android library
and only keeps other apps out.

## Outside the app

- **Backup:** the app does not take part in Android's cloud backup. Copying directly from an old phone to a new one is
  controlled by the phone's maker and may include the app's data.
- **Download and updates:** the app never looks for updates. When you open GitHub in the browser, GitHub receives the usual
  connection data such as your IP address; its own privacy statement applies.
- **The vendor app** is separate. This text does not describe it.

## Deleting data

Delete playlists in the app, or clear its storage or uninstall it in Android's settings. Clips on the badge are deleted in the
app under "Aufs Badge" or in the badge's own menu.

The statements above were checked against the source code and the built app. To have them checked independently, see
[`docs/audit-prompt.md`](docs/audit-prompt.md).
