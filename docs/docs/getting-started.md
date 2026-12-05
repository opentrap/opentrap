---
layout: default
title: Getting started
description: An introduction to Open Suite, its supported platforms, first launch, interface and a basic end-to-end workflow.
nav_order: 2
lead: A proxy-first workspace for web application testing, ready to run from one download.
---

# Getting started

Open Suite captures, inspects, replays and edits the traffic between a browser and a web application. It also crawls and audits a target for real vulnerabilities, with findings from the OWASP ZAP engine shown in a clear issue view. Everything sits in one window, with the whole toolset one click away.

It is built for penetration testers, bug bounty hunters, AppSec engineers and students who want a professional intercepting-proxy workflow without a commercial licence.

## Supported platforms

Open Suite ships one self-contained download per supported platform:

- **Linux x86-64**: an AppImage (`opensuite-x86_64.appimage`) needing glibc 2.17 or newer.
- **macOS 12 or later on Apple Silicon**: a disk image (`opensuite-macos-arm64.dmg`).
- **Windows 10 or 11, 64-bit**: a portable ZIP (`opensuite-windows-x64.zip`).

There are no Linux ARM64 builds, no Intel Mac builds and no 32-bit builds. The Java code is portable, but the packaged runtime and browser are pinned for each of the three platforms above.

## What you need

Nothing extra. Each release carries its own Java 25 runtime, the OWASP ZAP scan engine and a Chromium testing browser. Components set themselves up on first use, and nothing is downloaded later when you use a release package. You do not need Java installed on your machine.

See the [install guide]({{ site.baseurl }}/docs/install/) for the download and the first-launch prompts on each platform.

## First launch

Open or create a project before the main window appears. Open Suite shows a startup project dialog while nothing else is on screen, and builds the main window once you have made your choice. A project keeps the pages the crawl found, your own traffic and every finding with its request and response.

On first use, a certificate authority (CA) is generated locally in `~/.opensuite/ca/`. It is never transmitted. The bundled browser trusts it, so there is no certificate to install when you use that browser. Treat a copy of the CA as a credential: anyone who can read it can intercept the machine's proxied TLS traffic.

The scan engine is extracted once from the release into `~/.opensuite/engine` and then runs headless as its own process when you scan. The browser opens with an isolated profile under `~/.opensuite/browser`, already routed through the proxy and already trusting the CA. All of this lives in `~/.opensuite/`; see [Tools and data storage]({{ site.baseurl }}/docs/tools/) for the details.

## Understanding the interface

- **Tool tabs**: the strip across the window holds the tools, from Dashboard and Target through Proxy, Intruder, Repeater and the remaining tabs (scan checks live in Settings). Right-click any request or response to send it to another tool.
- **Settings gear**: the gear in the top bar opens one Settings dialog for every tool, including session handling rules, the testing browser and the scan configuration library. A tool can also take you straight to its own settings.
- **Memory indicator**: the figure at the bottom right is the total for everything Open Suite runs: the application, the scan engine, the browsers it starts and scan data held in memory, shown against the memory of the computer. Hover over it for the breakdown. On Linux it reads proportional set size from `/proc`; on macOS and Windows it reads process resident size, falling back to the JVM heap if process readings are unavailable.

Every history in the suite, from Proxy and Logger to Intruder results and Collaborator interactions, lists the newest entry at the top, so what just happened is in view.

## A basic workflow

1. **Open or create a project** at startup. A project is where your traffic and findings are kept; you decide where the file is saved.
2. **Set scope on Target.** Add a host or a path from the site map using the padlock, or add scope rules (URL prefixes or regex). Scope governs every tool and binds the scan engine, so a scan crawls and attacks only what the scope covers. The proxy can offer to stop recording out-of-scope traffic.
3. **Browse through the bundled browser.** On the Proxy tab, click **Open browser**. It starts with an isolated profile, routed through the proxy and trusting Open Suite's CA, so there is no setup to do. Intercept and edit traffic in Proxy; send interesting requests to Repeater or Intruder with a right-click.
4. **Run a scan from the Dashboard wizard.** Choose a configuration from Lightweight, Fast, Balanced or Deep, or build a Custom one. A scan can use the session your browser already has or a login of its own, with a session check you verify against a real response so the scan pauses and logs back in when the session ends. The live view shows the page the crawl has open, its requests and how far the audit has got on each address.
5. **Read the findings.** Issues appear with the request, the response and the matched evidence highlighted, ready to triage or hand to a developer.

That is the whole loop: project, scope, browse, intercept, scan, triage. The [Tools reference]({{ site.baseurl }}/docs/tools/) describes each tab in more detail, and the [FAQ]({{ site.baseurl }}/docs/faq/) answers common questions.
