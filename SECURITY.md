# Security

## Reporting a problem

Please use **Security → Report a vulnerability** on this project's GitHub page. The report stays private until it is fixed.
Do not attach personal photos, Bluetooth recordings or device addresses. This is a hobby project of one person, so an
answer can take some days.

Only the latest release gets fixes.

## What the design relies on

- No `INTERNET` permission, so the app itself cannot send anything over the network.
- No remote control, no code loaded later, no automatic updates.
- The app only connects to the badge the user picked, and sends only commands that are understood and documented
  ([`docs/protocol`](docs/protocol/)). It never updates firmware and never resets the badge.
- Pictures are checked before they are sent, because some formats stop the badge's player.

## Known limits

- The badge uses no Bluetooth pairing or encryption. Its authentication uses fixed values of the chip vendor, so it does not
  protect the badge against other people nearby while it shows its pairing screen.
- Reading the source does not prove that a download was built from it. [`docs/release.md`](docs/release.md) shows what can be
  checked and what cannot.
