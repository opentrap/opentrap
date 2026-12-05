# RPM specification for Open Suite (self-contained application bundle).
# Private libraries inside the bundled Temurin JDK and Chromium browser must
# not generate OS-wide Provides or unresolvable Requires.
%global __strip /bin/true
%global _build_id_links none
%global debug_package %{nil}
%global _binary_payload w3.zstdio
AutoReqProv: no

Name:           opensuite
Version:        %{opensuite_version}
Release:        1%{?dist}
Summary:        Open-source intercepting proxy and web security testing suite
License:        AGPL-3.0-or-later
URL:            https://scottsturrock.github.io/open-suite/
ExclusiveArch:  x86_64

Requires:       alsa-lib
Requires:       atk
Requires:       at-spi2-atk
Requires:       cairo
Requires:       cups-libs
Requires:       dbus-libs
Requires:       expat
Requires:       fontconfig
Requires:       freetype
Requires:       gdk-pixbuf2
Requires:       glib2
Requires:       gtk3
Requires:       libX11
Requires:       libX11-xcb
Requires:       libXcomposite
Requires:       libXdamage
Requires:       libXext
Requires:       libXfixes
Requires:       libXi
Requires:       libXrandr
Requires:       libXrender
Requires:       libXtst
Requires:       libdrm
Requires:       libxcb
Requires:       libxkbcommon
Requires:       mesa-libgbm
Requires:       nspr
Requires:       nss
Requires:       pango
Requires:       xdg-utils

%description
Open Suite is an intercepting proxy and web application security testing
workspace with Repeater, Intruder, Collaborator, Sequencer, Decoder, and
Comparer, backed by the OWASP ZAP scan engine and a bundled testing browser.
Build identifier: %{opensuite_build}.

%install
rm -rf %{buildroot}
mkdir -p %{buildroot}
cp -a %{opensuite_stage}/. %{buildroot}/

%post
if command -v gtk-update-icon-cache >/dev/null 2>&1; then
    gtk-update-icon-cache -q -f -t /usr/share/icons/hicolor || :
fi
if command -v update-desktop-database >/dev/null 2>&1; then
    update-desktop-database -q /usr/share/applications || :
fi

%postun
if command -v gtk-update-icon-cache >/dev/null 2>&1; then
    gtk-update-icon-cache -q -f -t /usr/share/icons/hicolor || :
fi
if command -v update-desktop-database >/dev/null 2>&1; then
    update-desktop-database -q /usr/share/applications || :
fi

%files
%defattr(-,root,root,0755)
%dir /usr/share/licenses/opensuite
%license /usr/share/licenses/opensuite/LICENSE
/opt/opensuite
/usr/bin/opensuite
/usr/share/applications/opensuite.desktop
/usr/share/icons/hicolor/scalable/apps/opensuite.svg
/usr/share/icons/hicolor/16x16/apps/opensuite.png
/usr/share/icons/hicolor/24x24/apps/opensuite.png
/usr/share/icons/hicolor/32x32/apps/opensuite.png
/usr/share/icons/hicolor/48x48/apps/opensuite.png
/usr/share/icons/hicolor/64x64/apps/opensuite.png
/usr/share/icons/hicolor/128x128/apps/opensuite.png
/usr/share/icons/hicolor/256x256/apps/opensuite.png
