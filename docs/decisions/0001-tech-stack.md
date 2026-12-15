# ADR 0001: Technology stack

- Status: proposed (owner approval of MVP/design pending)
- Date: 2026-12-14

## Context

The app is an Android-only phone app. It must talk BLE to one badge, convert media to MJPEG AVI at
368×368, run a playlist timer while the screen is off, and stay small enough that someone outside the
project can audit it. It should work without the `INTERNET` permission. The primary reference device
is a Samsung Galaxy S25+; the recipient's phone model is unknown.

## Decision

| Area | Choice | Reason |
|---|---|---|
| Language | Kotlin | Current Android standard, null safety, coroutines |
| UI | Jetpack Compose + Material 3 as the functional base, with a custom theme layer | Custom visual identity without fighting Views; good accessibility semantics |
| Concurrency | Coroutines, Flow, StateFlow | Serialised GATT queue, cancellable transfers |
| BLE | Platform `BluetoothGatt` behind our own `Transport` interface | No third-party BLE library needed; enables a fake transport for tests |
| Protocol | Own pure-Kotlin modules for the control channel, RCSP, E1 handshake and file transfer | Unit-testable without Android; fixtures from sanitised captures |
| Media decode | `MediaExtractor`/`MediaCodec` (video), `ImageDecoder` (images, animated GIF/WebP) | Platform APIs, no native libraries |
| Media encode | Own AVI (RIFF) muxer + `Bitmap.compress(JPEG)`; optional PCM 16 kHz mono | MJPEG-in-AVI is simple. This avoids FFmpeg binaries, which are large, licence-heavy and hard to audit. |
| Persistence | Room (library, playlists), DataStore (settings) | Standard and migration-friendly |
| Background | Foreground service of type `connectedDevice` while a playlist runs | Required for ongoing BLE work on Android 14+ |
| Min SDK | 33 for now (the BLE layer uses the API 33 write calls); 29 is possible with fallbacks once the recipient's phone is known | Wide coverage; Photo Picker is backported |
| Build | Gradle Kotlin DSL, version catalog, pinned versions, wrapper with checksum, dependency verification (to do) | Reproducibility and auditability |
| Modules | `core/protocol` (pure Kotlin), `core/media`, `core/badge`, `app` | Protocol and media logic testable apart from the UI |

## Notes

- 2026-12-15: the Compose BOM is pinned to 2026.06.00. Later BOMs need Android Gradle plugin 9.1 and
  compile SDK 37; that upgrade is left until after the first release.
- The vendor's authentication constants are read from a local `interop.properties` at build time and
  are not in the repository.

## Consequences

- No FFmpeg means effects such as stickers and text overlays are drawn with Android `Canvas` before JPEG encoding. That is enough for the planned features.
- The release manifest has to be checked for transitive `INTERNET` permissions.
- The playlist timer runs in the foreground service. WorkManager is not used for timing.
