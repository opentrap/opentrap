---
layout: default
title: Install
description: How to install the Open Suite AppImage, macOS disk image or Windows ZIP, with platform requirements and startup troubleshooting.
nav_order: 4
lead: One download per platform, with the Java runtime, scan engine and testing browser already inside.
---

# Install

Every release is one self-contained download. The Java runtime, OWASP ZAP scan engine and Chromium testing browser are bundled, so there is nothing to install alongside it and nothing is fetched later when you use a release package.

Get the files from the [download page]({{ site.baseurl }}/download/) or from the [GitHub releases](https://github.com/scottsturrock/open-suite/releases/latest). The permanent download links use `/releases/latest/download/<asset>` and always serve the newest release; see [Verify a download]({{ site.baseurl }}/docs/verify/) for how to check which release a link currently resolves to.

## Supported platforms and packages

| Platform | Package | Asset | Requirements |
|----------|---------|-------|--------------|
| Linux x86-64 | AppImage | `opensuite-x86_64.appimage` | glibc 2.17 or newer |
| macOS 12 or later, Apple Silicon | Disk image | `opensuite-macos-arm64.dmg` | Apple Silicon (arm64) |
| Windows 10 or 11, 64-bit | Portable ZIP | `opensuite-windows-x64.zip` | 64-bit Windows |

There are **no Linux ARM64, Intel Mac or 32-bit builds**. The code is portable Java, but the packaged runtime and browser are pinned per platform.

## Linux (AppImage)

Download `opensuite-x86_64.appimage`. Linux does not run a freshly downloaded file until you allow it, so mark it executable first.

With the file manager, no terminal needed:

1. Right-click **opensuite-x86_64.appimage** and choose **Properties**.
2. On the **Permissions** tab, tick **Allow executing file as a program**.
3. Close the dialog and double-click the file to launch Open Suite.

Or from a terminal:

```sh
wget https://github.com/scottsturrock/open-suite/releases/latest/download/opensuite-x86_64.appimage
chmod +x opensuite-x86_64.appimage
./opensuite-x86_64.appimage
```

Nothing is installed, and the browser and engine are inside the AppImage. It runs across mainstream distributions because the bundled runtime is built against an old glibc.

## macOS (Apple Silicon)

Download `opensuite-macos-arm64.dmg`, open it and drag **Open Suite** to Applications. It carries its own Java runtime, scan engine and browser.

The app is signed ad hoc, not with an Apple Developer ID, and is not notarised by Apple. macOS therefore refuses the first start once. Open **System Settings > Privacy & Security**, click **Open Anyway** beside the note about Open Suite and confirm. It starts normally from then on.

On a Mac, Cmd does what Ctrl does in every shortcut, and the menus sit in the window under the system title bar. Use **Settings > User interface > Display** if you want them merged into Open Suite's own title bar instead.

## Windows (64-bit)

Download `opensuite-windows-x64.zip`, unpack it anywhere and run **OpenSuite.exe** in the **OpenSuite** folder. Nothing is installed: the folder holds its own Java runtime, the release jar with the engine, and the browser, and it runs from wherever you unpacked it.

The program is not signed, so Windows SmartScreen asks once before the first start. Click **More info**, then **Run anyway**. It starts normally from then on.

## Common startup problems

- **The AppImage does nothing when double-clicked.** It is not executable yet. Use the file manager's Properties dialog as above, or `chmod +x opensuite-x86_64.appimage`.
- **macOS says the app cannot be opened.** This is expected on first launch because the app is ad hoc signed and not notarised. Use **System Settings > Privacy & Security > Open Anyway**.
- **SmartScreen blocks the Windows program.** Click **More info**, then **Run anyway**. The ZIP is not signed.
- **A blank white window on a tiling compositor.** Under sway, i3, Hyprland, river, dwl, bspwm and labwc, Java's X11 toolkit needs a hint. The AppImage and the dev launcher set `_JAVA_AWT_WM_NONREPARENTING=1` for these desktops automatically; if you launch the app another way, set that environment variable yourself before starting it.
- **Text or controls look too small or too large.** Scaling is detected and applied at startup, and can be changed under **Settings > User interface > Display**.
- **The bundled browser will not start.** Some systems, including recent Ubuntu releases, restrict unprivileged user namespaces. Tick **Settings > Tools > Browser > "Allow Open Suite's browser to run without a sandbox"** and restart the browser.
- **A component seems to be missing.** Release packages are complete: engine, browser, driver and runtime are all bundled. If you are running a development build from source instead, fetch the pinned engine, browser and JDK with `./fetch-zap.sh`, `./fetch-browser.sh` and `./fetch-jdk.sh`. A plain development jar with no browser installed can offer an in-app browser download the first time you open one.
- **Your platform is not listed.** There are no Linux ARM64, Intel Mac or 32-bit builds. Run one of the supported platforms above.

## Diagnostics

Uncaught errors are kept in `~/.opensuite/logs/errors.log`, even when the app was started from a desktop icon with no console. For a fuller trace, start the app with the `--debug` flag: each session then writes a dated file such as `~/.opensuite/logs/opensuite-20261203-190612.log` and prints the same lines to the console. The log records the Open Suite version, Java version and operating system at startup.

If something still does not work, [open an issue](https://github.com/scottsturrock/open-suite/issues) and say which version you are running (the timestamp in the title bar) and which platform and OS version you have. The macOS and Windows builds are newer than the Linux one, so reports from those platforms are especially useful. For questions about the safety of a download, see [Verify a download]({{ site.baseurl }}/docs/verify/).
