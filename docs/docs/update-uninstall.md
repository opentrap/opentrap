---
layout: default
title: Update and uninstall
description: Identify your Open Suite version, replace an AppImage, macOS app or Windows folder, and remove the app without losing your work.
nav_order: 5
lead: Releases are self-contained files, so updating means replacing a file and uninstalling means deleting it.
---

# Update and uninstall

Open Suite has no installer and no uninstaller. A release is a file or a folder you can delete. Your projects and local state are kept separately and are not removed when you replace or delete the application.

## Which version do I have?

The build identifier is a UTC timestamp in the form `YYYYMMDD-HHMMSS`, for example `20261203-190612`. It appears in the window's title bar and in the About box, and it is the release tag on GitHub. If the title bar says `dev`, you are running a development build rather than a release.

## Update

The permanent links use `/releases/latest/download/<asset>` and always serve the newest release. Check the [GitHub releases page](https://github.com/scottsturrock/open-suite/releases/latest) to see which tag the link currently points at before you download.

### Linux AppImage

Download the new `opensuite-x86_64.appimage` over the old one, mark it executable again if your file manager does not keep the bit, and run the new file. The asset keeps a fixed name, so the permanent link always gives you the newest build. A copy of the old AppImage that is already running keeps running from its own file; restart it to use the new build.

### macOS disk image

Download the new `opensuite-macos-arm64.dmg`, open it and drag the new **Open Suite** app to Applications, replacing the older one. If macOS will not let you replace it while the old app is open, quit the old app first, move it to the Trash, then copy the new one in. The first launch of a newly replaced app may again need **System Settings > Privacy & Security > Open Anyway**, because the app is ad hoc signed and not notarised.

### Windows ZIP

Download the new `opensuite-windows-x64.zip` and unpack it, then replace the existing **OpenSuite** folder with the new one. Quit the old app first. The folder is portable: it can live anywhere, and nothing is written into the system by an installer. Windows may ask about SmartScreen again for the new executable; choose **More info**, then **Run anyway**.

## Uninstall

There is nothing to uninstall through the operating system:

- **Linux**: delete the AppImage file.
- **macOS**: quit Open Suite and move **Open Suite.app** from Applications to the Trash.
- **Windows**: quit Open Suite and delete the unpacked **OpenSuite** folder.

None of these steps touches your projects or `~/.opensuite/`.

## What stays behind

- **Projects** are wherever you saved them. Open Suite does not move or delete them. You choose the location when you create or save a project.
- **`~/.opensuite/`** holds the extracted scan engine (`~/.opensuite/engine`), the bundled browser's profile (`~/.opensuite/browser`), saved settings, the locally generated CA in `~/.opensuite/ca/`, the extension list at `~/.opensuite/extensions.tsv`, and logs under `~/.opensuite/logs/`.
- Other small files under `~/.opensuite/`, such as the optional memory limit used at launch, are also kept.

The application does not delete these files during an update or when you remove the app. If you deliberately delete `~/.opensuite/`, Open Suite returns to first-run behaviour: a new CA is generated, the engine is extracted again and the browser gets a fresh profile.

## Preserving your work across upgrades

Before replacing or removing a release, make a backup of:

1. your project files, wherever you saved them;
2. the whole `~/.opensuite/` directory, including `ca/` and `extensions.tsv` if you use extensions.

Copy the backups back after installing the new release if you copied the application to a different machine or want to restore settings. The new release reads the same locations, so normally there is nothing to restore: your projects and `~/.opensuite/` files are simply left in place.

For questions about the integrity of a new download, see [Verify a download]({{ site.baseurl }}/docs/verify/).
