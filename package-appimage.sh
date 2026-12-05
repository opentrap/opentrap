#!/usr/bin/env bash
# Build a single-file, self-contained Open Suite AppImage for Linux.
#
# The result (dist/opensuite-x86_64.appimage) bundles a Java runtime, the scan
# engine, and the testing browser so a user downloads one file and runs it
# across distributions with nothing else to install.
set -euo pipefail
DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$DIR"
source "$DIR/tools/versions"
source "$DIR/tools/stage-linux-app.sh"

# appimagetool is executed as part of this build, so it is fetched pinned to
# the version and sha256 in tools/versions and cached per version under
# ~/.cache/opensuite. An unverified download is never run.
AIT="$HOME/.cache/opensuite/appimagetool-x86_64-${APPIMAGETOOL_VERSION}.AppImage"
if [ ! -x "$AIT" ]; then
    echo ">> fetching appimagetool ${APPIMAGETOOL_VERSION}"
    mkdir -p "$(dirname "$AIT")"
    curl -fsSL -o "$AIT" "https://github.com/AppImage/appimagetool/releases/download/${APPIMAGETOOL_VERSION}/appimagetool-x86_64.AppImage"
    got="$(sha256sum "$AIT" | cut -d' ' -f1)"
    if [ "$got" != "$APPIMAGETOOL_SHA256" ]; then
        echo "appimagetool sha256 mismatch:" >&2
        echo "  expected $APPIMAGETOOL_SHA256 (update the pin in tools/versions?)" >&2
        echo "  got      $got" >&2
        rm -f "$AIT"
        exit 1
    fi
    chmod +x "$AIT"
fi

stage_linux_app "$DIR"

echo ">> assembling AppDir (with a scale-probing launcher)"
rm -rf AppDir
mkdir -p AppDir/usr
cp -a "$OPENSUITE_STAGE_DIR/." AppDir/usr/
cp src/opensuite/ui/icons/opensuite_256.png AppDir/opensuite.png

write_linux_launcher AppDir/AppRun '"$HERE/usr/bin/OpenSuite"' 'HERE="$(dirname "$(readlink -f "$0")")"'

cat > AppDir/OpenSuite.desktop <<'DESK'
[Desktop Entry]
Type=Application
Name=Open Suite
Comment=Open web security testing proxy
Exec=OpenSuite
Icon=opensuite
Categories=Development;Network;Security;
Terminal=false
DESK

# The small program at the head of every AppImage. appimagetool would fetch it
# afresh on each run, unpinned, and a build fails whenever that fetch does. It
# is fetched once instead, checked against the sha256 in tools/versions, and
# kept beside appimagetool, so a release always carries the same known bytes.
AIR="$HOME/.cache/opensuite/appimage-runtime-x86_64-${APPIMAGE_RUNTIME_SHA256:0:16}"
if [ ! -s "$AIR" ]; then
    echo ">> fetching the AppImage runtime"
    mkdir -p "$(dirname "$AIR")"
    curl -fsSL -o "$AIR" "https://github.com/AppImage/type2-runtime/releases/download/continuous/runtime-x86_64"
fi
got="$(sha256sum "$AIR" | cut -d' ' -f1)"
if [ "$got" != "$APPIMAGE_RUNTIME_SHA256" ]; then
    echo "AppImage runtime sha256 mismatch:" >&2
    echo "  expected $APPIMAGE_RUNTIME_SHA256 (update the pin in tools/versions?)" >&2
    echo "  got      $got" >&2
    rm -f "$AIR"
    exit 1
fi

echo ">> packing the AppImage"
# Packed beside the old file and then moved over it in one step, so a copy of
# the old one that is running keeps the file it was started from.
rm -f dist/.opensuite-x86_64.appimage.new
ARCH=x86_64 "$AIT" --appimage-extract-and-run --runtime-file "$AIR" AppDir dist/.opensuite-x86_64.appimage.new
mv -f dist/.opensuite-x86_64.appimage.new dist/opensuite-x86_64.appimage

echo
echo "Built dist/opensuite-x86_64.appimage"
echo "Run it with:  chmod +x dist/opensuite-x86_64.appimage && ./dist/opensuite-x86_64.appimage"
