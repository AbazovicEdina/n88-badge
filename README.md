# N88 Badge (working title)

An independent, local-first Android app for the **N88 smart e-badge**, a round 1.85″ display badge.
It is an alternative to the vendor app. Its main goal is a **playlist of your own images, GIFs and videos**
that plays automatically on the badge.

> **Status: pre-alpha, protocol analysis.** There is no installable app yet. Nothing in this
> repository should be read as a confirmed hardware feature unless [`docs/protocol`](docs/protocol/)
> marks it as confirmed.

## Principles

- **Local-first:** no account, no cloud, no ads, no analytics or telemetry. The target is no `INTERNET` permission at all.
- **Your media stays yours:** media is processed on the phone and sent over Bluetooth only to the badge you select.
- **Auditable:** the full source code is public, with pinned dependencies and documented build and release steps.
- **Safe for the hardware:** no firmware updates, no factory reset, no blind writes. The vendor app keeps working.

## Documentation

| Topic | File |
|---|---|
| BLE protocol (independently documented) | [`docs/protocol/n88-ble-protocol.md`](docs/protocol/n88-ble-protocol.md) |
| Feasibility and playlist strategy | [`docs/feasibility.md`](docs/feasibility.md) |
| Architecture decisions | [`docs/decisions/`](docs/decisions/) |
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

To be decided before the first public release.
