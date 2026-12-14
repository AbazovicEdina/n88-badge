# Changelog

All notable changes to this project are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html). Every release gets a matching Git tag
(`vMAJOR.MINOR.PATCH`) and an Android `versionCode` that always increases.

## [Unreleased]

### Added

- Repository setup: `.gitignore` that blocks private reference material, signing keys and build output; `.gitattributes`.
- Independent BLE protocol notes for the N88 badge (connection, handshake, file transfer, media format).
- Feasibility notes for automatic playlists.
- Protocol notes from own hardware tests: deleting files, several uploads in one session, when the badge
  accepts a connection, and which functions it reports.
- Media notes from own hardware tests: very low frame rates work; frame reuse, empty frames and 4:4:4
  JPEG do not; photo quality default.
- ADR 0001: proposed technology stack.
