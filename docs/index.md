---
layout: default
title: Open Suite
---

<section class="hero"><div class="wrap">
  <div class="htext">
    <h1>Open Suite</h1>
    <div class="sub">A free, open-source alternative to Burp Suite</div>
    <p class="lead">Capture, inspect, replay and tamper with the traffic between a browser and a web application, then crawl and audit it for real vulnerabilities. One self-contained download, no licence gate, powered by the OWASP ZAP engine.</p>
    <div class="cta">
      <a class="btn btn-primary" href="https://github.com/scottsturrock/open-suite/releases/latest/download/opensuite-x86_64.appimage">{% include os-linux.html %}Download for Linux</a>
      <a class="btn btn-primary" href="https://github.com/scottsturrock/open-suite/releases/latest/download/opensuite-macos-arm64.dmg">{% include os-mac.html %}Download for Mac (Apple Silicon)</a>
      <a class="btn btn-primary" href="https://github.com/scottsturrock/open-suite/releases/latest/download/opensuite-windows-x64.zip">{% include os-windows.html %}Download for Windows</a>
      <a class="btn btn-ghost" href="https://github.com/scottsturrock/open-suite/releases/latest">Go straight to releases</a>
    </div>
  </div>
  <div class="hshot">
    <a class="shot" href="images/dashboard.png"><img src="images/dashboard.png" alt="Open Suite dashboard with a crawl and audit finished and the live table of the most serious vulnerabilities found"></a>
  </div>
</div></section>

<section class="osband" id="software-freedom"><div class="wrap">
  <div class="os-head">
    <h2>Free and open source</h2>
    <p>Open Suite is free and open source software, released under the GNU AGPL v3.0 with no licence gate on anything. We stand with the organisations that make free and open source software possible - if Open Suite is useful to you, consider supporting them.</p>
  </div>
  <div class="os-logos">
    <a href="https://www.fsf.org/" title="Free Software Foundation"><img src="images/orgs/fsf.png" alt="Free Software Foundation"></a>
    <a href="https://opensource.org/" title="Open Source Initiative"><img src="images/orgs/osi.svg" alt="Open Source Initiative"></a>
    <a href="https://sfconservancy.org/" title="Software Freedom Conservancy"><img src="images/orgs/sfc.svg" alt="Software Freedom Conservancy"></a>
    <a href="https://fsfe.org/" title="Free Software Foundation Europe"><img src="images/orgs/fsfe.svg" alt="Free Software Foundation Europe"></a>
    <a href="https://www.eff.org/" title="Electronic Frontier Foundation"><img src="images/orgs/eff.svg" alt="Electronic Frontier Foundation"></a>
  </div>
</div></section>

<section class="band" id="features"><div class="wrap">
  <h2>Everything in one window</h2>
  <p class="lead">A proxy-first workspace with the whole toolset one click away, built around a detection engine that holds up.</p>
  <div class="grid">
    <a class="shot" href="images/target.png"><img src="images/target.png" alt="Open Suite Target tab: site map, request list and the issues found with a full advisory beside them"></a>
    <ul class="checks">
      <li><span class="ic">{% include check.html %}</span><span><b>A complete proxy-first suite</b>Intercept, HTTP history, repeater, intruder, sequencer, decoder, comparer, an out-of-band collaborator and a full traffic logger.</span></li>
      <li><span class="ic">{% include check.html %}</span><span><b>Scanning that holds up</b>Crawl and audit for real vulnerabilities on the proven OWASP ZAP engine, with findings in a clear issue view and the evidence highlighted.</span></li>
      <li><span class="ic">{% include check.html %}</span><span><b>Guided from the start</b>Open or create a project at launch, then drive crawl-and-audit scans through a step-by-step wizard.</span></li>
      <li><span class="ic">{% include check.html %}</span><span><b>Scan configurations that fit the job</b>Pick a tier from Lightweight to Deep, or build a Custom scan with full control over crawl depth, attack strength and which inputs are tested.</span></li>
      <li><span class="ic">{% include check.html %}</span><span><b>Scope that keeps the noise out</b>Add a host or path to scope from the site map and the proxy offers to stop recording everything else. Filters on the site map and the history hide out-of-scope, not-found and static content, and a scan crawls and attacks only what the scope covers.</span></li>
      <li><span class="ic">{% include check.html %}</span><span><b>Newest first, everywhere</b>Every history in the suite, from the proxy and the Logger to Intruder results and Collaborator interactions, lists the latest entry at the top.</span></li>
      <li><span class="ic">{% include check.html %}</span><span><b>One self-contained file</b>Every release is one download per system (a Linux AppImage, a Mac disk image, a Windows zip) with its own runtime, the scan engine and the testing browser built in. Download it, run it, scan.</span></li>
      <li><span class="ic">{% include check.html %}</span><span><b>Open and hackable</b>Licensed under the GNU AGPL v3.0, so it stays open, with no licence gate on its core capabilities.</span></li>
      <li><span class="ic">{% include check.html %}</span><span><b>Built in the open</b>A <a href="https://github.com/scottsturrock/open-suite/blob/main/ROADMAP.md">public roadmap</a> with a reference code for every unbuilt feature, mirrored inside the app, and every contribution merged with full credit. No AI features, by design.</span></li>
    </ul>
  </div>
</div></section>

<section class="pad" id="screenshots"><div class="wrap">
  <div class="section-head">
    <h2>See it in action</h2>
    <p>A few views of the workspace. Click any screenshot for the full-size image.</p>
  </div>
  <div class="gallery">
    <a class="card" href="images/target.png"><img src="images/target.png" alt="Target tab: site map with a padlock per host, request list and issues with a full advisory"><div class="cap"><b>Target</b><span>Site map with a padlock per host and out-of-scope hosts greyed, every request in the middle, every issue on the right with its advisory, request and response beside it.</span></div></a>
    <a class="card" href="images/logger.png"><img src="images/logger.png" alt="Logger tab with a filterable table of every request"><div class="cap"><b>Logger</b><span>A complete, filterable record of every request Open Suite and the scan engine make, newest first and tagged by the tool that sent it. Nothing happens behind your back.</span></div></a>
  </div>
</div></section>

<section class="pad soft" id="get-started"><div class="wrap">
  <div class="section-head">
    <h2>Get started</h2>
    <p>One file. No Java to install, no parts missing: the runtime, the scan engine and the testing browser are inside it and set themselves up on first use.</p>
  </div>
  <div class="steps">
    <p style="text-align:center;margin-bottom:24px"><a class="btn btn-primary" href="https://github.com/scottsturrock/open-suite/releases/latest/download/opensuite-x86_64.appimage">{% include os-linux.html %}Download the latest AppImage</a></p>
    <p>Or download and run it from a terminal with one command:</p>
    <pre class="copy"><code>wget https://github.com/scottsturrock/open-suite/releases/latest/download/opensuite-x86_64.appimage &amp;&amp; chmod +x opensuite-x86_64.appimage &amp;&amp; ./opensuite-x86_64.appimage</code><button type="button" aria-label="Copy the command">Copy</button></pre>
    <p>You can also double-click the downloaded file in your file manager.</p>
    <p style="text-align:center;margin:32px 0 24px"><a class="btn btn-primary" href="https://github.com/scottsturrock/open-suite/releases/latest/download/opensuite-macos-arm64.dmg">{% include os-mac.html %}Download for Mac (Apple Silicon)</a></p>
    <p>On a Mac with Apple Silicon (macOS 12 or later), open the disk image and drag <b>Open Suite</b> to Applications. The app is not notarised by Apple, so the first start is refused once: open <b>System Settings &gt; Privacy &amp; Security</b>, click <b>Open Anyway</b> beside the note about Open Suite, and confirm. It starts normally from then on. The Mac version is new: if something does not work on your Mac, please <a href="https://github.com/scottsturrock/open-suite/issues">open an issue</a>.</p>
    <p style="text-align:center;margin:32px 0 24px"><a class="btn btn-primary" href="https://github.com/scottsturrock/open-suite/releases/latest/download/opensuite-windows-x64.zip">{% include os-windows.html %}Download for Windows</a></p>
    <p>On 64-bit Windows 10 or 11, unpack the zip anywhere and run <b>OpenSuite.exe</b> in the <b>OpenSuite</b> folder. Nothing is installed. The program is not signed, so Windows asks once before the first start: click <b>More info</b>, then <b>Run anyway</b>. The Windows version is new: if something does not work on your machine, please <a href="https://github.com/scottsturrock/open-suite/issues">open an issue</a>.</p>
  </div>
</div></section>

<section class="pad"><div class="wrap">
  <div class="section-head"><h2>Frequently asked</h2></div>
  <div class="faq">
    <div class="q"><b>Is there a free, open-source alternative to Burp Suite?</b><span>Yes. Open Suite offers the intercepting-proxy workflow Burp users know, with Proxy, Repeater, Intruder, Collaborator, Sequencer, Decoder and Comparer, under the AGPL-3.0 with no paid tier.</span></div>
    <div class="q"><b>How does Open Suite relate to OWASP ZAP?</b><span>It uses the OWASP ZAP engine for crawling and scanning and puts a familiar, recognisable interface on top: ZAP's detection in a proxy-first workspace.</span></div>
    <div class="q"><b>Which platforms does it run on?</b><span>Linux (one AppImage), Apple Silicon Macs (a disk image) and 64-bit Windows (a zip). Each download is self-contained, with the Java runtime, the scan engine and the testing browser inside.</span></div>
    <div class="q"><b>How big do project files get?</b><span>Small for what they hold. The crawl, your own traffic and every finding are kept in full; the audit's thousands of probe requests are kept as headers only, so a scan-heavy project is roughly a tenth of the size. Project &gt; Project size shows where the bytes go, Save copy writes a smaller copy with in-scope items only, and Settings &gt; Project can keep every probe body if you want it.</span></div>
    <div class="q"><b>Is it really free?</b><span>Yes, released under the GNU AGPL v3.0, with every capability open and nothing reserved for a paid edition.</span></div>
    <div class="q"><b>How do I contribute, and what is still to build?</b><span>The <a href="https://github.com/scottsturrock/open-suite/blob/main/ROADMAP.md">roadmap</a> lists every feature laid out in the interface but not implemented yet, each with a reference code. Pick one, open a pull request, and it is merged with full credit. See <a href="https://github.com/scottsturrock/open-suite/blob/main/CONTRIBUTING.md">CONTRIBUTING.md</a>.</span></div>
  </div>
</div></section>
