# N88 Badge

**[App herunterladen](https://github.com/AbazovicEdina/n88-badge/releases/latest/download/n88-badge.apk)** · [Alle Versionen](https://github.com/AbazovicEdina/n88-badge/releases)

Eigene Playlists aus Fotos, GIFs und Videos für das N88 E-Badge. Ohne Konto, ohne Internet, ohne Werbung.

1. Auf **App herunterladen** tippen und die Datei öffnen. Du brauchst Android 13 oder neuer.
2. Fragt das Handy nach, die Installation erlauben.
3. Meldet ein Samsung-Handy „Unbekannte App gesperrt“: in den Einstellungen nach „Automatische Sperre“ suchen, kurz
   ausschalten, App installieren, wieder einschalten.

**Updates** sind freiwillig: die neue Version hier laden und öffnen, ohne die alte zu löschen. Playlists bleiben erhalten.
Was die App mit deinen Daten macht, steht kurz und auf Deutsch in [`PRIVACY.md`](PRIVACY.md).

---

An independent, local-first Android app for the **N88 smart e-badge**, a round 1.85″ display badge. It is an
alternative to the vendor app. It renders a **playlist of your own photos, GIFs and videos** into one looping clip that
the badge plays on its own, without the phone. Playlists can also be sent to someone else as a gift file, through
any messenger. The app's interface is in German.

## Principles

- **Local-first:** no account, no cloud, no ads, no analytics or telemetry, and no `INTERNET` permission.
- **Your media stays yours:** media is processed on the phone and sent over Bluetooth only to the badge you select.
- **Auditable:** the full source code is public, with pinned dependencies and documented build and release steps
  ([`docs/release.md`](docs/release.md)).
- **Safe for the hardware:** no firmware updates, no factory reset, no blind writes. The vendor app keeps working.

## Building

Requirements: JDK 17 and the Android SDK (platform 36).

```
./gradlew test testDebugUnitTest :app:assembleDebug
```

| Module | Content |
|---|---|
| `core/protocol` | Pure Kotlin: control channel, RCSP framing, E1 handshake, file transfer |
| `core/media` | Photo and video conversion to 368 × 368 MJPEG AVI clips |
| `core/badge` | Bluetooth LE link and badge session |
| `app` | The Android app |

The badge accepts commands only after an authentication step that uses fixed values set by the chip
vendor. They are not part of this repository. To talk to a badge, copy `interop.properties.example` to
`interop.properties` and fill them in. The tests and the build work without them.

## Documentation

| Topic | File |
|---|---|
| BLE protocol (independently documented) | [`docs/protocol/n88-ble-protocol.md`](docs/protocol/n88-ble-protocol.md) |
| Feasibility and playlist strategy | [`docs/feasibility.md`](docs/feasibility.md) |
| Design system | [`docs/design-system.md`](docs/design-system.md) |
| Architecture decisions | [`docs/decisions/`](docs/decisions/) |
| Privacy and permissions | [`PRIVACY.md`](PRIVACY.md) |
| Security, reporting a problem | [`SECURITY.md`](SECURITY.md) |
| Release steps, checking a download | [`docs/release.md`](docs/release.md) |
| Prompt for an independent review | [`docs/audit-prompt.md`](docs/audit-prompt.md) |
| Changelog | [`CHANGELOG.md`](CHANGELOG.md) |

## Disclaimer

- **Unofficial.** This is an independent, non-commercial hobby project for personal use. It is not
  affiliated with, endorsed by or sponsored by the badge's manufacturer, the vendor app's developer or
  the chip vendor. Product names and trademarks belong to their owners and are used only to describe
  compatibility.
- **Interoperability only.** The app was written so it can work with a badge the author owns. It
  contains no code, assets, firmware or libraries from the vendor app or the device. The protocol notes
  describe behaviour observed on the author's own device and are published only as far as needed to
  work with it.
- **No firmware changes.** The app does not modify, update or replace the badge's firmware, and the
  vendor app keeps working alongside it.
- **No warranty.** The software is provided "as is", without any warranty. Use it at your own risk; a
  firmware update by the manufacturer may stop it from working.

## About this project

Parts of the code and documentation were written with an AI coding assistant and reviewed by the author.

## License

The code is under the [MIT License](LICENSE).

The app bundles three fonts under the [SIL Open Font License 1.1](https://openfontlicense.org):
Fraunces, DM Sans and Caveat. Its icons use shapes from Google's
[Material Icons](https://github.com/google/material-design-icons) under the Apache License 2.0. All license texts are
in `app/src/main/assets/licenses/`.
