#!/usr/bin/env bash
# Builds and checks the release APK. Publishes nothing. See docs/release.md.
# Usage: tools/build-release.sh [--skip-tests]     Needs JAVA_HOME (JDK 17) and the Android SDK.
set -euo pipefail
cd "$(dirname "$0")/.."

fail() { echo "STOP: $*" >&2; exit 1; }
[ -f keystore.properties ] || fail "keystore.properties is missing, the APK would be unsigned"
[ -f interop.properties ] || fail "interop.properties is missing, the app could not talk to a badge"

sdk="${ANDROID_HOME:-$(sed -n 's/^sdk\.dir=//p' local.properties | sed 's/\\\\/\//g; s/\\:/:/g')}"
tools="$(ls -d "$sdk"/build-tools/* | sort -V | tail -1)"
tasks=(:app:assembleRelease)
[ "${1:-}" = "--skip-tests" ] || tasks+=(test testDebugUnitTest lintDebug)
./gradlew --parallel -q "${tasks[@]}"

apk=app/build/release/n88-badge.apk
mkdir -p "$(dirname "$apk")"
cp app/build/outputs/apk/release/app-release.apk "$apk"

"$tools/aapt2" dump badging "$apk" > "$apk.txt"
"$tools/aapt2" dump permissions "$apk" | sed -n "s/^uses-permission: name=//p" | sed "s/ usesPermissionFlags=/ /; s/'//g" | tr -d '\r' | sort > "$apk.permissions.txt"
grep -q "application-debuggable" "$apk.txt" && fail "the APK is a debug build"
diff -u tools/permissions.txt "$apk.permissions.txt" || fail "the permissions changed; update PRIVACY.md and tools/permissions.txt"

# unpacked text of all files: nothing from the developer's machine may be inside
unpacked="$(mktemp -d)"; trap 'rm -rf "$unpacked"' EXIT
(cd "$unpacked" && "${JAVA_HOME:+$JAVA_HOME/bin/}jar" xf "$OLDPWD/$apk")
if grep -raliE "[a-z]:[\\\\/]+users[\\\\/]|/home/[a-z]" "$unpacked"; then fail "personal paths in the files above"; fi
if grep -raliw "$(whoami)" "$unpacked"; then fail "the developer's user name is in the files above"; fi

# on Windows the launcher is apksigner.bat
if [ -f "$tools/lib/apksigner.jar" ]; then signer=("${JAVA_HOME:+$JAVA_HOME/bin/}java" -jar "$tools/lib/apksigner.jar"); else signer=("$tools/apksigner"); fi
cert="$("${signer[@]}" verify --print-certs "$apk" | sed -n 's/^Signer #1 certificate SHA-256 digest: //p')"
want="$(sed -n 's/^SHA-256  //p' docs/release.md | tr -d ':' | tr 'A-F' 'a-f')"
[ -n "$cert" ] && [ "$cert" = "$want" ] || fail "not signed with the certificate in docs/release.md"

echo "Ready: $apk ($(du -h "$apk" | cut -f1))"
sed -n "s/^package: \(.*\) platformBuild.*/\1/p" "$apk.txt"
echo "commit $(git rev-parse --short HEAD)$([ -z "$(git status --porcelain)" ] || echo ' + uncommitted changes: do not publish')"
sha256sum "$apk" | sed 's/ .*//; s/^/SHA-256 /'
