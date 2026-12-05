#!/usr/bin/env bash
# Shared staging helper for Linux packages (AppImage, DEB, RPM).
#
# Fetches the pinned portable Temurin JDK if absent, builds the self-contained
# release jar via ./release.sh, creates a jpackage app-image under
# build/appimage/OpenSuite using the trimmed portable runtime, bundles the
# pinned Chromium and chromedriver under lib/browser/, and exports:
#   OPENSUITE_STAGE_DIR   path to build/appimage/OpenSuite
#   OPENSUITE_TS          UTC build timestamp (YYYYMMDD-HHMMSS)
#   OPENSUITE_VERSION     dotted numeric version (YYYY.M.S)
#
# Also defines write_linux_launcher <dest> <target_bin_expr> so every Linux
# package format shares the exact same HiDPI, WM, and memory launcher logic.

stage_linux_app() {
    local dir="$1"
    umask 022
    cd "$dir"

    # The bundled runtime must come from the pinned portable Temurin JDK (built
    # against glibc 2.17) so packages run across older distributions as well.
    [ -x "$dir/jdk/bin/javac" ] || ./fetch-jdk.sh
    export JAVA_HOME="$dir/jdk"
    export PATH="$dir/jdk/bin:$PATH"

    ls "$dir"/engine/zap-*.jar >/dev/null 2>&1 || { echo "engine/ is missing. Run ./fetch-zap.sh first." >&2; return 1; }
    if [ ! -x "$dir/browser/chrome-linux/chrome" ] || [ ! -x "$dir/browser/chromedriver" ]; then
        echo "browser/ is missing or incomplete. Run ./fetch-browser.sh first." >&2
        return 1
    fi

    echo ">> building the self-contained release jar"
    ./release.sh
    local jar jarname ts version
    jar="$(ls -t "$dir"/dist/opensuite_*.jar | head -1)"
    jarname="$(basename "$jar")"
    ts="${jarname#opensuite_}"
    ts="${ts%.jar}"
    version="${ts:0:4}.$((10#${ts:4:4})).$((10#${ts:9:6}))"

    echo ">> assembling a portable Java runtime from the bundled JDK"
    rm -rf "$dir/build/otin" "$dir/build/appimage" "$dir/build/runtime"
    mkdir -p "$dir/build/otin"
    cp "$jar" "$dir/build/otin/"
    # Keep bin/java and the full module set: the ZAP engine runs in a separate
    # JVM started from java.home/bin/java, and Temurin ships without jmods.
    cp -a "$dir/jdk" "$dir/build/runtime"
    rm -rf "$dir/build/runtime/lib/src.zip" "$dir/build/runtime/include" \
           "$dir/build/runtime/man" "$dir/build/runtime/demo" \
           "$dir/build/runtime/sample" "$dir/build/runtime/jmods"

    echo ">> jpackage: self-contained app image ($version)"
    jpackage --type app-image --name OpenSuite --app-version "$version" \
        --input "$dir/build/otin" --main-jar "$jarname" --main-class opensuite.ui.Main \
        --icon "$dir/src/opensuite/ui/icons/opensuite_256.png" \
        --runtime-image "$dir/build/runtime" \
        --java-options "-XX:MaxRAMPercentage=50 -XX:+UseG1GC -Xms64m -XX:MinHeapFreeRatio=10 -XX:MaxHeapFreeRatio=30 -XX:G1PeriodicGCInterval=15000" \
        --dest "$dir/build/appimage"

    local stage="$dir/build/appimage/OpenSuite"
    if [ ! -x "$stage/bin/OpenSuite" ]; then
        echo "jpackage did not produce $stage/bin/OpenSuite" >&2
        return 1
    fi

    echo ">> adding the browser"
    mkdir -p "$stage/lib/browser"
    cp -a "$dir/browser/chrome-linux" "$stage/lib/browser/"
    cp -a "$dir/browser/chromedriver" "$stage/lib/browser/"
    if command -v strip >/dev/null 2>&1; then
        strip --strip-unneeded "$stage/lib/browser/chrome-linux/chrome" \
            "$stage/lib/browser/chromedriver" 2>/dev/null || true
    fi

    OPENSUITE_STAGE_DIR="$stage"
    OPENSUITE_TS="$ts"
    OPENSUITE_VERSION="$version"
    export OPENSUITE_STAGE_DIR OPENSUITE_TS OPENSUITE_VERSION
}

# Write the shared POSIX sh launcher script to $1, exec'ing $2.
# Optional $3 is an extra preamble inserted after #!/bin/sh (e.g. HERE=... for AppImage).
write_linux_launcher() {
    local dest="$1"
    local target_bin="$2"
    local preamble="${3:-}"

    {
        printf '#!/bin/sh\n'
        if [ -n "$preamble" ]; then printf '%s\n' "$preamble"; fi
        cat <<'COMMON'
# Java's X11 toolkit assumes a reparenting window manager. Under tiling and
# wlroots-family compositors, Swing windows paint blank white without this hint.
if [ -z "${_JAVA_AWT_WM_NONREPARENTING+x}" ]; then
  for d in $(printf '%s' "${XDG_CURRENT_DESKTOP:-}" | tr ':' ' ' | tr '[:upper:]' '[:lower:]'); do
    case "$d" in
      sway|i3|hyprland|river|dwl|bspwm|labwc) export _JAVA_AWT_WM_NONREPARENTING=1; break ;;
    esac
  done
fi
COMMON
        cat <<PROBE
# Probe the configured HiDPI scale up front before the main JVM starts.
case "\${JAVA_TOOL_OPTIONS:-}" in
  *sun.java2d.uiScale*) SCALE="" ;;
  *) SCALE="\${OPENSUITE_SCALE:-\$($target_bin --print-scale 2>/dev/null | tr -d '[:space:]')}" ;;
esac
case "\$SCALE" in
  ''|*[!0-9.]*) ;;
  *) export JAVA_TOOL_OPTIONS="\${JAVA_TOOL_OPTIONS:+\$JAVA_TOOL_OPTIONS }-Dsun.java2d.uiScale=\$SCALE -Dopensuite.scaled=\$SCALE" ;;
esac
PROBE
        cat <<'TAIL'
# Settings > Suite > Performance > Maximum memory usage writes ~/.opensuite/memory-mb.
if [ -r "$HOME/.opensuite/memory-mb" ]; then
  MB="$(tr -cd '0-9' < "$HOME/.opensuite/memory-mb" | cut -c1-7)"
  if [ -n "$MB" ] && [ "$MB" -ge 256 ]; then export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:+$JAVA_TOOL_OPTIONS }-Xmx${MB}m"; fi
fi
# Prevent glibc from holding large per-thread arenas indefinitely.
export MALLOC_ARENA_MAX="${MALLOC_ARENA_MAX:-2}"
TAIL
        printf 'exec %s "$@"\n' "$target_bin"
    } > "$dest"
    chmod 0755 "$dest"
}

# Stage /usr/share/applications/opensuite.desktop and hicolor icons under $1.
install_linux_desktop_assets() {
    local dir="$1"
    local root="$2"
    local exec_line="$3"

    local appdir="$root/usr/share/applications"
    local iconroot="$root/usr/share/icons/hicolor"
    mkdir -p "$appdir" "$iconroot/scalable/apps"

    install -m 0644 "$dir/icon/opensuite.svg" "$iconroot/scalable/apps/opensuite.svg"
    local size
    for size in 16 24 32 48 64 128 256; do
        mkdir -p "$iconroot/${size}x${size}/apps"
        install -m 0644 "$dir/src/opensuite/ui/icons/opensuite_${size}.png" \
            "$iconroot/${size}x${size}/apps/opensuite.png"
    done

    {
        grep -v '^Exec=' "$dir/icon/opensuite.desktop"
        printf 'Exec=%s\n' "$exec_line"
    } > "$appdir/opensuite.desktop"
    chmod 0644 "$appdir/opensuite.desktop"
}
