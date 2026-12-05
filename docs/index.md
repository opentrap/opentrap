---
layout: default
title: Open Suite
description: A free, open-source alternative to Burp Suite - an intercepting proxy and web application security testing suite with Repeater, Intruder and Collaborator, powered by the OWASP ZAP engine.
---

<section class="hero">
  <div class="wrap hero-inner">
    <div>
      <p class="sub">Free and open-source web security testing</p>
      <h1>Open Suite</h1>
      <p class="lead">An intercepting proxy and a complete web application security workspace. Capture traffic, explore a site, replay requests and run a crawl-and-audit scan, all in one window and all under the AGPL.</p>
      <div class="cta">
        <a class="btn btn-primary" href="{{ site.baseurl }}/download/">Download Open Suite</a>
        <a class="btn btn-ghost" href="{{ site.baseurl }}/docs/getting-started/">Get started</a>
        <a class="btn btn-ghost" href="https://github.com/scottsturrock/open-suite">View on GitHub</a>
      </div>
      <p class="hero-note">One self-contained download per system. Java, the OWASP ZAP engine and the testing browser are bundled inside.</p>
    </div>
    <div class="hshot">
      <a href="{{ site.baseurl }}/images/dashboard.png">
        <img src="{{ site.baseurl }}/images/dashboard.png" alt="Open Suite dashboard showing a finished crawl, a running audit and a table of findings" width="1920" height="1080">
      </a>
    </div>
  </div>
</section>

<section class="osband" id="software-freedom">
  <div class="wrap">
    <h2>Free and open source</h2>
    <p>Open Suite is released under the GNU AGPL v3.0. There is no paid tier and no feature gate, and the tools you use are the tools anyone can read and improve.</p>
    <div class="os-logos">
      <a href="https://www.fsf.org/"><img src="{{ site.baseurl }}/images/orgs/fsf.png" alt="Free Software Foundation" loading="lazy"></a>
      <a href="https://www.opensource.org/"><img src="{{ site.baseurl }}/images/orgs/osi.svg" alt="Open Source Initiative" loading="lazy"></a>
      <a href="https://sfconservancy.org/"><img src="{{ site.baseurl }}/images/orgs/sfc.svg" alt="Software Freedom Conservancy" loading="lazy"></a>
      <a href="https://www.fsfe.org/"><img src="{{ site.baseurl }}/images/orgs/fsfe.svg" alt="Free Software Foundation Europe" loading="lazy"></a>
      <a href="https://www.eff.org/"><img src="{{ site.baseurl }}/images/orgs/eff.svg" alt="Electronic Frontier Foundation" loading="lazy"></a>
    </div>
  </div>
</section>

<section class="band" id="features">
  <div class="wrap">
    <h2>Everything in one window</h2>
    <p class="intro">A proxy-first workflow with the tools around it, so a request you just intercepted is a request you can scan, replay, fuzz or compare without changing applications.</p>
    <div class="grid">
      <div class="shot">
        <a href="{{ site.baseurl }}/images/target.png">
          <img src="{{ site.baseurl }}/images/target.png" alt="Open Suite target tab with a site map tree and the scope controls" width="1920" height="1080" loading="lazy">
        </a>
      </div>
      <ul class="checks">
        <li>{% include check.html %}<div><strong>A complete proxy-first suite.</strong><span>Intercept, inspect, replay, fuzz and log HTTP and WebSocket traffic.</span></div></li>
        <li>{% include check.html %}<div><strong>Scanning on the OWASP ZAP engine.</strong><span>Crawl and audit with a widely trusted detection engine, from a guided wizard.</span></div></li>
        <li>{% include check.html %}<div><strong>Guided from the first launch.</strong><span>Open or create a project, then drive a scan through a step-by-step configuration.</span></div></li>
        <li>{% include check.html %}<div><strong>Scan tiers that fit the job.</strong><span>Pick Lightweight, Fast, Balanced or Deep, or build a Custom scan with full control over depth and strength.</span></div></li>
        <li>{% include check.html %}<div><strong>Scope that keeps the noise out.</strong><span>Add hosts and paths to scope, and let every tool and the scan engine obey it.</span></div></li>
        <li>{% include check.html %}<div><strong>Newest first, everywhere.</strong><span>History, logger, intruder results and collaborator interactions show what just happened at the top.</span></div></li>
        <li>{% include check.html %}<div><strong>One self-contained file.</strong><span>Every release carries its own Java runtime, scan engine and testing browser.</span></div></li>
        <li>{% include check.html %}<div><strong>Open and hackable.</strong><span>AGPL v3.0, with a documented tool contract and Java extensions loaded from a jar.</span></div></li>
        <li>{% include check.html %}<div><strong>Built in the open.</strong><span>A public <a href="https://github.com/scottsturrock/open-suite/blob/main/ROADMAP.md">roadmap</a> and contributions credited in the repository. No AI features, by design.</span></div></li>
      </ul>
    </div>
  </div>
</section>

<section class="pad" id="screenshots">
  <div class="wrap">
    <div class="section-head">
      <h2>See it in action</h2>
      <p>The same workspace follows a request from the proxy to the site map, the logger and the findings list.</p>
    </div>
    <div class="gallery">
      <a class="card" href="{{ site.baseurl }}/images/target.png">
        <img src="{{ site.baseurl }}/images/target.png" alt="Site map tree with filtered hosts and issue counts" width="1920" height="1080" loading="lazy">
        <span class="cap"><b>Target</b><span>The site map, filters and suite-wide scope that keeps every tool and scan bounded.</span></span>
      </a>
      <a class="card" href="{{ site.baseurl }}/images/logger.png">
        <img src="{{ site.baseurl }}/images/logger.png" alt="Logger table listing requests made by the application and the scan engine" width="1920" height="1080" loading="lazy">
        <span class="cap"><b>Logger</b><span>Every request Open Suite and the scan engine make, newest first and tagged by tool.</span></span>
      </a>
    </div>
  </div>
</section>

<section class="pad soft" id="get-started">
  <div class="wrap">
    <div class="section-head">
      <h2>Get started in minutes</h2>
      <p>Pick your system, download the one file and run it. There is nothing to install and no separate runtime to fetch.</p>
    </div>
    <div class="download-grid">
      <div class="tile">
        <h3>{% include os-linux.html %} Linux</h3>
        <p class="meta">64-bit x86, glibc 2.17 or newer. One AppImage.</p>
        <a class="btn btn-primary" href="{{ site.baseurl }}/download/#linux">Linux download</a>
      </div>
      <div class="tile">
        <h3>{% include os-mac.html %} macOS</h3>
        <p class="meta">Apple Silicon, macOS 12 or later. Disk image (.dmg).</p>
        <a class="btn btn-primary" href="{{ site.baseurl }}/download/#macos">macOS download</a>
      </div>
      <div class="tile">
        <h3>{% include os-windows.html %} Windows</h3>
        <p class="meta">64-bit Windows 10 or 11. Portable ZIP.</p>
        <a class="btn btn-primary" href="{{ site.baseurl }}/download/#windows">Windows download</a>
      </div>
    </div>
    <div class="steps">
      <h3>From the terminal (Linux AppImage)</h3>
      <p>Fetch and start the latest Linux AppImage with one command. The permanent link always serves the newest release.</p>
      <pre class="copy"><code>f=opensuite-x86_64.appimage \
  &amp;&amp; wget https://github.com/scottsturrock/open-suite/releases/latest/download/$f \
  &amp;&amp; chmod +x $f \
  &amp;&amp; ./$f</code><button type="button" aria-label="Copy the command">Copy</button></pre>
      <p class="hero-note">Prefer step-by-step instructions? Read <a href="{{ site.baseurl }}/docs/getting-started/">getting started</a> or the <a href="{{ site.baseurl }}/download/">downloads and verification guide</a>.</p>
    </div>
  </div>
</section>

<section class="pad" id="faq">
  <div class="wrap">
    <div class="section-head">
      <h2>Frequently asked</h2>
      <p>Short answers to the questions people ask most. The <a href="{{ site.baseurl }}/docs/faq/">full FAQ</a> goes into more detail.</p>
    </div>
    <div class="faq">
      <details><summary>Is there a free, open-source alternative to Burp Suite?</summary><p>Yes. Open Suite offers the intercepting-proxy workflow with Proxy, Repeater, Intruder, Collaborator, Sequencer, Decoder and Comparer, under the AGPL v3.0 with no paid tier.</p></details>
      <details><summary>How is this different from OWASP ZAP?</summary><p>Open Suite uses the ZAP engine for crawling and scanning and puts a proxy-first, Burp-style interface on top of it. All detection comes from ZAP.</p></details>
      <details><summary>Which platforms are supported?</summary><p>64-bit Linux through an AppImage, Apple Silicon macOS through a disk image, and 64-bit Windows through a portable zip. Each bundles its own runtime, engine and browser. There are no Linux ARM64, Intel Mac or 32-bit builds yet.</p></details>
      <details><summary>Does anything need installing?</summary><p>No. Java, the scan engine and the testing browser are inside each download. On macOS you drag the app to Applications; on Windows you unpack the zip and run OpenSuite.exe.</p></details>
      <details><summary>Is it really free?</summary><p>Yes. Open Suite is released under the GNU AGPL v3.0. Every capability is open, with nothing reserved for a paid edition.</p></details>
      <details><summary>How can I contribute?</summary><p>Changes come in as pull requests from a fork. Read <a href="https://github.com/scottsturrock/open-suite/blob/main/CONTRIBUTING.md">CONTRIBUTING.md</a> and pick an item from the <a href="https://github.com/scottsturrock/open-suite/blob/main/ROADMAP.md">public roadmap</a>.</p></details>
    </div>
  </div>
</section>
