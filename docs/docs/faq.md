---
layout: default
title: FAQ
description: Answers to common questions about Open Suite, its tools, platforms, extensions, updates and local data.
nav_order: 9
lead: Short answers, with links to the pages that go into detail.
---

# FAQ

## Is there a free, open-source alternative to Burp Suite?

Yes. Open Suite gives you the intercepting-proxy workflow Burp users know, with Proxy, HTTP history, Repeater, Intruder, Collaborator, Sequencer, Decoder and Comparer, under the GNU AGPL v3.0 with no paid tier and no feature gate. Start with [Getting started]({{ site.baseurl }}/docs/getting-started/).

## How does Open Suite relate to OWASP ZAP?

Open Suite uses the OWASP ZAP engine for crawling and scanning and puts a familiar, Burp-style interface and workflow on top of it. ZAP runs headless as its own process; all detection comes from it, and its findings are mapped into Open Suite's issue view. If you trust ZAP's detection but want a proxy-first workspace, Open Suite is that front end. A small add-on of our own runs inside the engine for things its API does not offer. See [Tools and reference]({{ site.baseurl }}/docs/tools/).

## Which tools and platforms does it support?

The toolset includes Dashboard, Target, Proxy, Logger, Intruder, Repeater, Collaborator, Sequencer, Decoder, Comparer, Organizer, Extensions and Discover (with Scanner checks under Settings). It runs on Linux x86-64 (glibc 2.17 or newer), macOS 12 or later on Apple Silicon, and 64-bit Windows 10 or 11. There are no Linux ARM64, Intel Mac or 32-bit builds. See [Tools]({{ site.baseurl }}/docs/tools/) and [Install]({{ site.baseurl }}/docs/install/).

## What is bundled with a download?

Each release is one self-contained file or folder holding its own Java 25 runtime, the OWASP ZAP scan engine and a Chromium testing browser. The engine is extracted once to `~/.opensuite/engine` on first use, and the browser runs with an isolated profile under `~/.opensuite/browser`, already routed through the proxy and trusting the CA. Nothing is downloaded later when you use a release package. See [Getting started]({{ site.baseurl }}/docs/getting-started/).

## Why does the browser need a first-run setting, or refuse to start?

The bundled browser is already configured for the proxy. On systems that restrict unprivileged user namespaces, such as recent Ubuntu releases, it starts only once you tick **Settings > Tools > Browser > "Allow Open Suite's browser to run without a sandbox"**. On macOS the *app* is refused on first launch for a different reason: it is ad hoc signed and not notarised, so you need **System Settings > Privacy & Security > Open Anyway**. On Windows, click **More info**, then **Run anyway** in SmartScreen. See [Install]({{ site.baseurl }}/docs/install/).

## Is the Mac app notarised, and is the Windows ZIP signed?

No. The macOS app is signed ad hoc so Apple Silicon will run it, but it is not notarised by Apple. The Windows ZIP is not signed. Download only from the official GitHub releases and check the published digest. The details are in [Verify a download]({{ site.baseurl }}/docs/verify/).

## What does the figure at the bottom right of the window mean?

It is the memory total for everything Open Suite runs: the application, the scan engine, the browsers it starts and scan data held in memory, shown against the computer's memory. Hover over it for a breakdown. On Linux it reads proportional set size from `/proc`; on macOS and Windows it reads process resident size, falling back to the JVM heap only if process readings are unavailable.

## How big do project files get?

Small for what they hold. A project keeps every page the crawl fetched, everything you did by hand and every finding with its full request and response. An audit sends thousands of probe requests per endpoint, and those probe responses are saved as headers only by default, so a scan-heavy project is roughly a tenth of the size it would otherwise be. The Logger still lists every probe while the session is open. **Settings > Project > Logging** can keep the probe response bodies and cap large response bodies, and **Settings > Project > Scope** can stop recording out-of-scope traffic. **Project > Project size** shows where the bytes go, and **Project > Save copy** writes a smaller copy with in-scope items only.

## Is it really free?

Yes. Open Suite is released under the GNU AGPL v3.0, with every capability open and nothing reserved for a paid edition. You may use, study, modify and share it; if you distribute a modified version or run one as a network service, you release your changes under the same licence.

## Can I write an extension?

Yes. An extension is a jar added under **Extensions > Installed**, with one class implementing `opensuite.core.ToolModule` as its entry point. It runs on a thread of its own, its tab joins the strip, and a sink it declares appears in the "send to" menus. A saved state may contain only JDK value and collection types and the suite's own classes. The list is kept in `~/.opensuite/extensions.tsv`, and extensions reload at startup when both the global auto-reload option and the row's Auto-reload box are ticked. See [Tools]({{ site.baseurl }}/docs/tools/) and the project's `CONTRACT.md` and `CONTRIBUTING.md`.

## How do I update or remove Open Suite?

There is no installer or uninstaller. Replace the AppImage, the app in Applications, or the extracted Windows folder with the new release; to remove it, delete that file or folder. Your projects are wherever you saved them, and `~/.opensuite/` (settings, CA, engine, browser profile and extensions list) is left alone. Back up both before upgrading if you want a safety copy. See [Update and uninstall]({{ site.baseurl }}/docs/update-uninstall/).

## Where do settings and other data live?

Every tool's settings are in the one Settings dialog opened with the gear in the top bar: project-scoped settings are written into the project file, while suite-wide preferences live in Java user preferences (`opensuite.v1`). Local state lives in `~/.opensuite/`: the extracted engine, browser profile, CA in `ca/`, extension list at `extensions.tsv` and logs under `logs/`. The CA is generated locally on first use and never transmitted; treat it as a credential. There is no telemetry. See [Tools]({{ site.baseurl }}/docs/tools/).

## How do I contribute, and what is still to build?

Contributions of any size are welcome, from a one-line fix to a whole tool, and every change is reviewed, merged and credited. The [roadmap](https://github.com/scottsturrock/open-suite/blob/main/ROADMAP.md) lists features laid out in the interface but not yet implemented, each with a reference code; the Discover > Roadmap tab shows the same list in the app. See [CONTRIBUTING.md](https://github.com/scottsturrock/open-suite/blob/main/CONTRIBUTING.md) to get started. Found a security problem in Open Suite itself? Use the private channel described on the [security page]({{ site.baseurl }}/docs/security/).
