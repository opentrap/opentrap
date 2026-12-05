#!/usr/bin/env bash
# Build a native Debian/Ubuntu .deb package for 64-bit x86 Linux:
#   dist/opensuite-amd64.deb
#
# Reuses tools/stage-linux-app.sh so the runtime, release jar, bundled ZAP
# engine, Chromium browser, and launcher match the AppImage build. Requires
# dpkg-deb, ./fetch-zap.sh, and ./fetch-browser.sh (JDK is fetched if missing).
set -euo pipefail
umask 022
DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$DIR"

command -v dpkg-deb >/dev/null 2>&1 || { echo "dpkg-deb is required to build a .deb package." >&2; exit 1; }
source "$DIR/tools/stage-linux-app.sh"

stage_linux_app "$DIR"

PKG="$DIR/build/deb/opensuite"
rm -rf "$PKG"
mkdir -p "$PKG/DEBIAN" "$PKG/opt/opensuite" "$PKG/usr/bin" "$PKG/usr/share/doc/opensuite"

cp -a "$OPENSUITE_STAGE_DIR/." "$PKG/opt/opensuite/"
write_linux_launcher "$PKG/usr/bin/opensuite" '"/opt/opensuite/bin/OpenSuite"'
install_linux_desktop_assets "$DIR" "$PKG" "/usr/bin/opensuite %f"

cat > "$PKG/usr/share/doc/opensuite/copyright" <<'COPY'
Format: https://www.debian.org/doc/packaging-manuals/copyright-format/1.0/
Upstream-Name: Open Suite
Source: https://github.com/scottsturrock/open-suite

Files: *
Copyright: Open Suite Contributors
License: AGPL-3.0-or-later
 Open Suite is free software: you can redistribute it and/or modify
 it under the terms of the GNU Affero General Public License as
 published by the Free Software Foundation, either version 3 of the
 License, or (at your option) any later version.
 .
 The complete text of the license is shipped in LICENSE.gz or in the
 upstream repository at https://github.com/scottsturrock/open-suite.
COPY
gzip -cn "$DIR/LICENSE" > "$PKG/usr/share/doc/opensuite/LICENSE.gz"
chmod 0644 "$PKG/usr/share/doc/opensuite/copyright" "$PKG/usr/share/doc/opensuite/LICENSE.gz"

SIZE_KB="$(du -sk "$PKG/opt" "$PKG/usr" | awk '{sum += $1} END {print sum}')"

cat > "$PKG/DEBIAN/control" <<CTRL
Package: opensuite
Version: ${OPENSUITE_VERSION}-1
Section: net
Priority: optional
Architecture: amd64
Installed-Size: ${SIZE_KB}
Maintainer: Open Suite Contributors <opensuite@users.noreply.github.com>
Homepage: https://scottsturrock.github.io/open-suite/
Depends: libasound2t64 | libasound2, libatk-bridge2.0-0t64 | libatk-bridge2.0-0, libatk1.0-0t64 | libatk1.0-0, libatspi2.0-0t64 | libatspi2.0-0, libc6 (>= 2.17), libcairo2, libcups2t64 | libcups2, libdbus-1-3, libdrm2, libexpat1, libfontconfig1, libfreetype6, libgbm1, libgdk-pixbuf-2.0-0 | libgdk-pixbuf2.0-0, libglib2.0-0t64 | libglib2.0-0, libgtk-3-0t64 | libgtk-3-0, libnspr4, libnss3, libpango-1.0-0, libx11-6, libx11-xcb1, libxcb1, libxcomposite1, libxdamage1, libxext6, libxfixes3, libxi6, libxkbcommon0, libxrandr2, libxrender1, libxtst6, xdg-utils
Description: Open-source intercepting proxy and web security testing suite
 Open Suite is an intercepting proxy and web application security testing
 workspace with Repeater, Intruder, Collaborator, Sequencer, Decoder, and
 Comparer, backed by the OWASP ZAP scan engine and a bundled testing browser.
 Build identifier: ${OPENSUITE_TS}.
CTRL

cat > "$PKG/DEBIAN/postinst" <<'POSTINST'
#!/bin/sh
set -e
if [ "$1" = "configure" ]; then
    if command -v gtk-update-icon-cache >/dev/null 2>&1; then
        gtk-update-icon-cache -q -f -t /usr/share/icons/hicolor || true
    fi
    if command -v update-desktop-database >/dev/null 2>&1; then
        update-desktop-database -q /usr/share/applications || true
    fi
fi
POSTINST
chmod 0755 "$PKG/DEBIAN/postinst"

cat > "$PKG/DEBIAN/postrm" <<'POSTRM'
#!/bin/sh
set -e
if [ "$1" = "remove" ] || [ "$1" = "purge" ]; then
    if command -v gtk-update-icon-cache >/dev/null 2>&1; then
        gtk-update-icon-cache -q -f -t /usr/share/icons/hicolor || true
    fi
    if command -v update-desktop-database >/dev/null 2>&1; then
        update-desktop-database -q /usr/share/applications || true
    fi
fi
POSTRM
chmod 0755 "$PKG/DEBIAN/postrm"

(
    cd "$PKG"
    LC_ALL=C find opt usr -type f -print0 | LC_ALL=C sort -z | xargs -0 md5sum > DEBIAN/md5sums
)
chmod 0644 "$PKG/DEBIAN/md5sums"

mkdir -p "$DIR/dist"
rm -f "$DIR/dist/.opensuite-amd64.new.deb"
dpkg-deb -Zxz -z1 --build --root-owner-group "$PKG" "$DIR/dist/.opensuite-amd64.new.deb"
mv -f "$DIR/dist/.opensuite-amd64.new.deb" "$DIR/dist/opensuite-amd64.deb"

echo
echo "Built dist/opensuite-amd64.deb ($(du -h "$DIR/dist/opensuite-amd64.deb" | cut -f1)), version ${OPENSUITE_VERSION}-1 (build ${OPENSUITE_TS})"
echo "Install with:  sudo apt install ./dist/opensuite-amd64.deb"
