#!/usr/bin/env bash
# Report whether the tools Open Suite bundles have newer upstream releases, and
# whether the jars in lib/ are the ones tools/versions pins.
#
# It changes nothing: it prints the pinned version, the latest upstream
# version and whether an update is available, so you can decide what to bump
# in tools/versions. Run it before every release.
#
# With --strict it also fails (exit 1) when a library, the Java runtime or the
# scan engine is behind, when a browser pin has grown old, when a jar in lib/ does not match
# its pinned hash, or when a lookup failed: a check that could not look is not
# a check that passed. The weekly workflow runs it that way.
#
# Deliberately not set -e: one failed upstream lookup must not stop the rest of
# the report.
set -u
DIR="$(cd "$(dirname "$0")/.." && pwd)"
source "$DIR/tools/versions"
STRICT=0; [ "${1:-}" = "--strict" ] && STRICT=1
BAD=0

row() { printf '  %-17s pinned %-10s latest %-10s %s\n' "$1" "$2" "$3" "$4"; }

# check <name> <pinned> <latest>: a version that should equal the newest release.
check() {
    local st
    if [ -z "$3" ]; then st="LOOKUP FAILED"; BAD=1
    elif [ "$2" != "$3" ]; then st="UPDATE AVAILABLE"; BAD=1
    else st="up to date"; fi
    row "$1" "${2:-?}" "${3:-?}" "$st"
}

# Chromium snapshots are built continuously, so a pin is always behind the
# newest one. It counts as old past about this many revisions (several months).
CHROMIUM_OLD=60000
# browser <name> <pinned revision> <latest revision>
browser() {
    local st
    if [ -z "$3" ]; then st="LOOKUP FAILED"; BAD=1
    elif [ $(( $3 - $2 )) -gt "$CHROMIUM_OLD" ]; then st="OLD: $(( $3 - $2 )) revisions behind"; BAD=1
    else st="$(( $3 - $2 )) revisions behind, within $CHROMIUM_OLD"; fi
    row "$1" "$2" "${3:-?}" "$st"
}

# The newest release of a Maven Central artifact, from its own metadata file.
maven() {
    curl -fsS --max-time 20 "https://repo1.maven.org/maven2/$1/maven-metadata.xml" 2>/dev/null \
        | grep -oE '<release>[^<]*' | head -1 | cut -d'>' -f2
}
snapshot() { curl -fsS --max-time 20 "https://commondatastorage.googleapis.com/chromium-browser-snapshots/$1/LAST_CHANGE" 2>/dev/null; }

# jar <file in lib/> <pinned sha256>
jar() {
    local got
    got="$( { sha256sum "$DIR/lib/$1" 2>/dev/null || shasum -a 256 "$DIR/lib/$1" 2>/dev/null; } | cut -d' ' -f1)"
    if [ -n "$got" ] && [ "$got" = "$2" ]; then printf '  %-30s matches its pinned hash\n' "$1"
    else printf '  %-30s DOES NOT MATCH its pinned hash\n' "$1"; BAD=1; fi
}

echo "Open Suite bundled tool versions:"
echo

# ZAP engine: latest GitHub release tag.
ZAP_LATEST=$(curl -fsS --max-time 20 https://api.github.com/repos/zaproxy/zaproxy/releases/latest 2>/dev/null \
    | grep -oE '"tag_name": *"[^"]*"' | head -1 | cut -d'"' -f4 | sed 's/^v//')
check "zap-engine" "${ZAP_VERSION:-}" "$ZAP_LATEST"

# The Java runtime every package carries: the newest Temurin release of the pinned major.
JDK_LATEST=$(curl -fsS --max-time 20 "https://api.adoptium.net/v3/assets/latest/${JDK_VERSION%%.*}/hotspot?os=linux&architecture=x64&image_type=jdk" 2>/dev/null \
    | grep -oE '"release_name": *"[^"]*"' | head -1 | cut -d'"' -f4 | sed 's/^jdk-//')
check "java-runtime" "$JDK_VERSION" "$JDK_LATEST"

# Chromium: the latest snapshot revision for each platform.
browser "chromium" "$CHROMIUM_REVISION" "$(snapshot Linux_x64)"
browser "chromium-windows" "$CHROMIUM_REVISION_WINDOWS" "$(snapshot Win_x64)"
browser "chromium-mac" "$CHROMIUM_REVISION_MAC_ARM" "$(snapshot Mac_Arm)"

# The vendored jars: the newest release on Maven Central.
check "bouncycastle" "$BOUNCYCASTLE_VERSION" "$(maven org/bouncycastle/bcprov-jdk18on)"
check "brotli-dec" "$BROTLI_DEC_VERSION" "$(maven org/brotli/dec)"

echo
echo "Vendored jars in lib/:"
echo
jar "bcprov-jdk18on-$BOUNCYCASTLE_VERSION.jar" "$BOUNCYCASTLE_PROV_SHA256"
jar "bcpkix-jdk18on-$BOUNCYCASTLE_VERSION.jar" "$BOUNCYCASTLE_PKIX_SHA256"
jar "bcutil-jdk18on-$BOUNCYCASTLE_VERSION.jar" "$BOUNCYCASTLE_UTIL_SHA256"
jar "dec-$BROTLI_DEC_VERSION.jar" "$BROTLI_DEC_SHA256"

echo
echo "To update: edit tools/versions (a version and its SHA256 together),"
echo "then run the matching fetch script (./fetch-zap.sh, ./fetch-browser.sh)"
echo "or replace the jar in lib/."

if [ "$STRICT" = 1 ] && [ "$BAD" = 1 ]; then
    echo
    echo "Something above needs attention." >&2
    exit 1
fi
