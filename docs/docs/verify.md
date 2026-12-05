---
layout: default
title: Verify a download
description: How to verify Open Suite downloads with checksums, an SBOM and build attestations, and what each check does and does not prove.
nav_order: 6
lead: Check what a file is, where it came from and how it was built, using what the release actually provides.
---

# Verify a download

## Use the official source only

Download Open Suite from the [GitHub releases of scottsturrock/open-suite](https://github.com/scottsturrock/open-suite/releases/latest) or from the links on the [download page]({{ site.baseurl }}/download/). Do not use third-party mirrors or copies shared elsewhere. The permanent links use `/releases/latest/download/<asset>`:

- `opensuite-x86_64.appimage`
- `opensuite-macos-arm64.dmg`
- `opensuite-windows-x64.zip`

`latest/download` always serves the newest release, so check which tag it resolves to before assuming you have a particular version. On GitHub, open the releases page and look at the tag the latest link points at, or follow the link and check the tag in the resulting URL. The build identifier in the app's title bar and About box is a UTC timestamp such as `20261203-190612`, which is also the release tag.

## Check a SHA-256 checksum

GitHub shows a SHA-256 digest for each release asset. If a release also provides a `SHA256SUMS` file, put it in the same directory as the download and check with `sha256sum -c` on Linux or macOS:

```sh
sha256sum -c SHA256SUMS
```

On macOS, if `sha256sum` is not installed, the built-in `shasum` can check the same file:

```sh
shasum -a 256 -c SHA256SUMS
```

On Windows, compute the digest with `certutil`:

```powershell
certutil -hashfile opensuite-windows-x64.zip SHA256
```

or with PowerShell itself:

```powershell
Get-FileHash -Algorithm SHA256 .\opensuite-windows-x64.zip
```

Compare the result with the digest published on the GitHub release page. A matching digest tells you the bytes you have are the bytes the release page lists. It does not by itself tell you who put them there: a checksum published on the same page as the file is an **integrity** check, not an **authenticity** check, unless you got that checksum through a channel you already trust.

## Inspect a CycloneDX SBOM

A CycloneDX software bill of materials (SBOM) is a structured inventory of the components in a build. If the release includes one, open it in a text editor or inspect it with `jq`:

```sh
jq '.components[] | {name, version, purl}' bom.json
```

Replace `bom.json` with the actual SBOM file name in the release. This lists the named components and their versions so you can compare them with what you expect, for example the Java runtime, the scan engine and bundled libraries. An SBOM describes what is in a package; it does not prove the package was built by the project.

Checksums and component lists may not be attached to every release. Use what the release page actually provides; the asset digests shown by GitHub are the baseline check available for every download.

## Verify a build provenance attestation

A GitHub build provenance attestation is a signed statement about how an artifact was built: which repository and workflow produced it, from which source. With the GitHub CLI installed, verify an asset against this repository:

```sh
gh attestation verify opensuite-x86_64.appimage --repo scottsturrock/open-suite
```

Use the file name of the asset you downloaded for the other platforms as well. This check is only meaningful if the release you downloaded actually has an attestation; if the CLI reports that none is found, the release does not provide one, and there is nothing to verify this way.

## What each check means

- **Checksums** prove **integrity**: the file matches a published digest. They catch a corrupt or truncated download. A checksum from the same release page is not an independent statement of who built the file.
- **Digital signatures** prove **authenticity**: a signature made with a key you trust tells you who signed the artifact. These packages are **not digitally signed for authenticity**: the macOS app is signed ad hoc by the build so Apple Silicon will run it, but it is not notarised, and the Windows ZIP is not signed at all. Do not treat ad hoc signing as a developer identity check.
- **Attestations** describe **provenance**: they tie an artifact to a particular build workflow and source revision. They say how it was built, not whether it matches a digest you happened to find elsewhere.
- **Reproducible builds** would let an independent party rebuild from source and compare bytes. The build pins its bundled tools and their hashes in `tools/versions`, but a byte-for-byte reproduction of a release is not something this project currently claims.

If a check fails, do not run the file. Delete it, download again from the official release, and if the problem continues, [open an issue](https://github.com/scottsturrock/open-suite/issues) saying which asset and release tag you checked. For reporting a problem in Open Suite itself, use the private channel described on the [security page]({{ site.baseurl }}/docs/security/).
