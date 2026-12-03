#!/usr/bin/env bash
# Publish a release to GitHub from the artefacts in dist/.
#
# Run this only after the AppImage in dist/ has been tested by hand.
#
# A release is published with one file, the AppImage, which carries the Java
# runtime and the scan engine; the macOS disk image is built and attached by the
# macOS app workflow once the release is published. Nothing is ever shipped with parts missing, so the jar
# is not published. The asset keeps a fixed name, so the permanent link
#   https://github.com/scottsturrock/open-suite/releases/latest/download/opensuite-x86_64.appimage
# always serves the newest release. The version is the release tag, and the
# app shows it in its title bar and about box.
#
# Usage: ./publish.sh <timestamp> <notes-file>
#   timestamp   the build to publish, e.g. 20261019-085441 (dist/opensuite_<timestamp>.jar)
#   notes-file  markdown release notes
set -e
DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$DIR"

TS="${1:?usage: ./publish.sh <timestamp> <notes-file>}"
NOTES="${2:?usage: ./publish.sh <timestamp> <notes-file>}"
REPO="scottsturrock/open-suite"
JAR="dist/opensuite_${TS}.jar"
APP="dist/opensuite-x86_64.appimage"

[ -f "$JAR" ] || { echo "missing $JAR"; exit 1; }
[ -f "$APP" ] || { echo "missing $APP"; exit 1; }
[ -f "$NOTES" ] || { echo "missing notes file $NOTES"; exit 1; }

# The AppImage must have been built from this jar.
STAGE="$(mktemp -d)"
( cd "$STAGE" && "$DIR/$APP" --appimage-extract >/dev/null 2>&1 )
if [ ! -f "$STAGE/squashfs-root/usr/lib/app/opensuite_${TS}.jar" ]; then
    echo "the AppImage does not contain opensuite_${TS}.jar; rebuild it with ./package-appimage.sh"
    rm -rf "$STAGE"; exit 1
fi
rm -rf "$STAGE/squashfs-root"

# Fixed asset name.
cp "$APP" "$STAGE/opensuite-x86_64.appimage"

echo ">> publishing $TS"
gh release create "$TS" "$STAGE/opensuite-x86_64.appimage" \
    --repo "$REPO" --title "Open Suite $TS" --notes-file "$NOTES" --latest

echo ">> verifying"
for name in opensuite-x86_64.appimage; do
    local_sum="$( { sha256sum "$STAGE/$name" 2>/dev/null || shasum -a 256 "$STAGE/$name"; } | cut -d' ' -f1)"
    remote_sum="$(gh release view "$TS" --repo "$REPO" --json assets \
        --jq ".assets[] | select(.name==\"$name\") | .digest" | sed 's/^sha256://')"
    target="$(curl -sI "https://github.com/$REPO/releases/latest/download/$name" \
        | grep -i '^location' | grep -o 'releases/download/[^/]*' || true)"
    if [ "$local_sum" = "$remote_sum" ] && [ "$target" = "releases/download/$TS" ]; then
        echo "   ok  $name  (checksum matches, latest link -> $TS)"
    else
        echo "   FAIL $name  local=$local_sum remote=$remote_sum latest->$target"
        rm -rf "$STAGE"; exit 1
    fi
done
rm -rf "$STAGE"
echo "Published https://github.com/$REPO/releases/tag/$TS"
