#!/usr/bin/env bash
# Build a native Fedora/RHEL-compatible .rpm package for 64-bit x86 Linux:
#   dist/opensuite-x86_64.rpm
#
# Reuses tools/stage-linux-app.sh so the runtime, release jar, bundled ZAP
# engine, Chromium browser, and launcher match the AppImage build. Requires
# rpmbuild, ./fetch-zap.sh, and ./fetch-browser.sh (JDK is fetched if missing).
set -euo pipefail
umask 022
DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$DIR"

command -v rpmbuild >/dev/null 2>&1 || { echo "rpmbuild is required to build an .rpm package." >&2; exit 1; }
source "$DIR/tools/stage-linux-app.sh"

stage_linux_app "$DIR"

RPMTOP="$DIR/build/rpm"
STAGE="$RPMTOP/stage"
rm -rf "$RPMTOP"
mkdir -p "$RPMTOP"/{BUILD,RPMS,SOURCES,SPECS,SRPMS} \
         "$STAGE/opt/opensuite" "$STAGE/usr/bin" "$STAGE/usr/share/licenses/opensuite"

cp -a "$OPENSUITE_STAGE_DIR/." "$STAGE/opt/opensuite/"
write_linux_launcher "$STAGE/usr/bin/opensuite" '"/opt/opensuite/bin/OpenSuite"'
install_linux_desktop_assets "$DIR" "$STAGE" "/usr/bin/opensuite %f"
install -m 0644 "$DIR/LICENSE" "$STAGE/usr/share/licenses/opensuite/LICENSE"

rpmbuild -bb \
    --target x86_64 \
    --define "_topdir $RPMTOP" \
    --define "opensuite_version $OPENSUITE_VERSION" \
    --define "opensuite_build $OPENSUITE_TS" \
    --define "opensuite_stage $STAGE" \
    "$DIR/tools/opensuite.spec"

RPM="$(find "$RPMTOP/RPMS" -name '*.rpm' -type f | head -1)"
[ -n "$RPM" ] || { echo "rpmbuild did not produce an .rpm file" >&2; exit 1; }

mkdir -p "$DIR/dist"
rm -f "$DIR/dist/.opensuite-x86_64.new.rpm"
cp -f "$RPM" "$DIR/dist/.opensuite-x86_64.new.rpm"
mv -f "$DIR/dist/.opensuite-x86_64.new.rpm" "$DIR/dist/opensuite-x86_64.rpm"

echo
echo "Built dist/opensuite-x86_64.rpm ($(du -h "$DIR/dist/opensuite-x86_64.rpm" | cut -f1)), version ${OPENSUITE_VERSION} (build ${OPENSUITE_TS})"
echo "Install with:  sudo dnf install ./dist/opensuite-x86_64.rpm"
