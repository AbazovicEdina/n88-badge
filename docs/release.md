# Releases

## Checking a download

Every release lists the SHA-256 checksum of `n88-badge.apk`. The app is always signed with the same certificate:

```
SHA-256  C2:5E:78:45:3C:27:CA:B8:62:20:64:C2:C8:43:AC:CA:02:07:C9:43:84:E4:0C:90:B9:3B:F5:E2:68:7A:42:44
```

```
sha256sum n88-badge.apk                       # must match the release page
apksigner verify --print-certs n88-badge.apk  # must show the certificate above
aapt2 dump permissions n88-badge.apk          # must not list android.permission.INTERNET
```

Android itself refuses an update that is signed with another certificate.

**What this does not prove.** The checksum shows that the file is the one from the release page, not that it was built from the
public source. The release APK contains the two authentication values of the chip vendor (see the README), which are not in the
repository, so a build of your own is not byte-identical. Reproducible builds have not been tested.

## Making a release

Needed on the developer's machine, both ignored by Git: `interop.properties`, and `keystore.properties` with `storeFile`
(relative to this folder), `storePassword`, `keyAlias` and `keyPassword`. The key is kept outside the repository, with a copy in a
second safe place: without it no update can be installed over an existing app.

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`. Move the entries under "Unreleased" in `CHANGELOG.md` to the
   new version.
2. If the database changed: a new schema file in `app/schemas` and a tested migration.
3. `tools/build-release.sh` runs the tests and lint, builds the APK, checks signature, permissions and contents, and prints the
   checksum.
4. On a phone: install it over the previous version. Playlists must still be there. Send a clip to a badge, if one is at hand,
   and say in the notes what was not tested on hardware.
5. Commit, merge, and tag the commit `vMAJOR.MINOR.PATCH`.
6. Publish a GitHub release for the tag with `n88-badge.apk` (always this name, the download link depends on it), the checksum
   and the changelog entries.
