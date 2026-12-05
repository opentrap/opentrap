---
layout: default
title: Security
description: How to report a vulnerability in Open Suite privately, and how to use the suite safely given its trust boundaries.
nav_order: 7
lead: Open Suite holds a position of trust on the machine it runs on, so security reports and safe usage matter.
---

# Security

Open Suite is a security testing tool and holds a position of trust on the machines it runs on: it installs a per-user certificate authority for TLS interception, records the full traffic that passes through it and drives an embedded scan engine. Bugs in that surface are taken seriously.

This page summarises the project's policy. The authoritative text is [SECURITY.md in the repository](https://github.com/scottsturrock/open-suite/blob/main/SECURITY.md); if the two ever disagree, follow SECURITY.md.

## Report a vulnerability privately

Use GitHub's private vulnerability reporting on the repository: **Security > Report a vulnerability**. That reaches the maintainers directly and keeps your report private until a fix is out.

If you cannot use that channel, open a regular issue containing no details and say how we can reach you; the maintainers will follow up privately. Include, as far as you can:

- the commit or release you tested;
- steps to reproduce, or a proof of concept;
- what an attacker could gain and any conditions required;
- whether the issue is in Open Suite itself, in the pinned OWASP ZAP engine or in the bundled Chromium build.

**Scope.** Open Suite's own code and the build and packaging scripts are in scope, including CA and keystore handling, the proxy and its parsers, project file handling and the scripts that fetch the engine, browser and JDK. Out of scope are vulnerabilities in the applications you test, in the ZAP engine itself (report those to the ZAP team), in Chromium builds (report those upstream), and issues that require an attacker to already control the machine Open Suite runs on.

**Handling.** Reports are acknowledged, normally within a few days. Fixes for confirmed issues ship in the next release when that is soon, or in a dedicated release when it is not. Credit in the release notes is given by default; tell the maintainers if you prefer to remain anonymous.

**Safe research.** Testing Open Suite against software you own or are authorised to test is fine. Do not test it against third-party systems, and do not run a live intercepting proxy against traffic you are not authorised to intercept.

## Trust boundaries and safe usage

- **The proxy CA is a credential.** Open Suite's CA lives in `~/.opensuite/ca/` and is generated locally on first use; it is never transmitted anywhere. Anyone who can read that file can intercept the machine's proxied TLS traffic, so treat a copy of it as a credential and do not share it.
- **Per-host CA.** The Proxy tool offers certificate authority handling per host. Only add hosts you intend to intercept.
- **The proxy sees everything.** Traffic through Open Suite is recorded in full, including request and response bodies, and is kept in the project you save. Be mindful of secrets and personal data in that traffic and in the project file you share.
- **An embedded scan engine.** The OWASP ZAP engine runs headless as its own process, driven over a local API, and a small Open Suite add-on extends it where its API falls short. All detection comes from ZAP.
- **An embedded browser profile.** The testing browser uses an isolated profile under `~/.opensuite/browser`, already routed through the proxy and trusting the CA. That profile contains the session state used for browsing and scans; protect it as you would any logged-in browser profile.
- **Authorised targets only.** Run scans and intercept traffic only against applications you own or are authorised to test. The engine is bound to the suite scope: a scan that cannot be bound to the scope fails rather than running unbounded. Set your scope before you scan.
- **Local by design.** State is kept on your machine and is not sent to third-party services. There is no telemetry and no AI features, because sending traffic to a third-party model is not acceptable in the environments this tool is used in.

## Verify your download

Download only from the project's official GitHub releases, and check the asset digest before running it. The macOS disk image is ad hoc signed and not notarised, and the Windows ZIP is not signed, so checksums and other published evidence matter. See [Verify a download]({{ site.baseurl }}/docs/verify/) for the commands and for what checksums, signatures, attestations and reproducible builds each prove.
