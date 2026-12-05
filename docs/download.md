---
layout: default
title: Download Open Suite
description: Download Open Suite for Linux, macOS or Windows, with system requirements, installation steps and checksum verification.
---

<section class="page-header">
  <div class="wrap">
    <h1>Download Open Suite</h1>
    <p class="lead">Choose your system. Each download is a self-contained package with its own Java 25 runtime, OWASP ZAP scan engine and Chromium testing browser inside.</p>
  </div>
</section>

<section class="pad">
  <div class="wrap">
    <div class="download-grid">
      <div class="tile" id="linux">
        <h2>{% include os-linux.html %} Linux x86-64</h2>
        <p class="meta">AppImage. glibc 2.17 or newer, 64-bit x86.</p>
        <ul>
          <li>Portable single file, no installation</li>
          <li>Runs across mainstream distributions</li>
          <li>Java, ZAP engine and browser bundled</li>
        </ul>
        <a class="btn btn-primary" href="https://github.com/scottsturrock/open-suite/releases/latest/download/opensuite-x86_64.appimage">Download AppImage</a>
      </div>
      <div class="tile" id="macos">
        <h2>{% include os-mac.html %} macOS (Apple Silicon)</h2>
        <p class="meta">Disk image (.dmg). macOS 12 or later on M-series Macs.</p>
        <ul>
          <li>Drag Open Suite to Applications</li>
          <li>Ad hoc signed, not notarised by Apple</li>
          <li>Java, ZAP engine and browser bundled</li>
        </ul>
        <a class="btn btn-primary" href="https://github.com/scottsturrock/open-suite/releases/latest/download/opensuite-macos-arm64.dmg">Download DMG</a>
      </div>
      <div class="tile" id="windows">
        <h2>{% include os-windows.html %} Windows x64</h2>
        <p class="meta">Portable ZIP. 64-bit Windows 10 or 11.</p>
        <ul>
          <li>Unpack anywhere and run OpenSuite.exe</li>
          <li>Not signed, so SmartScreen asks once</li>
          <li>Java, ZAP engine and browser bundled</li>
        </ul>
        <a class="btn btn-primary" href="https://github.com/scottsturrock/open-suite/releases/latest/download/opensuite-windows-x64.zip">Download ZIP</a>
      </div>
    </div>

    <div class="notice">
      <p><strong>Current platform scope:</strong> there are no native Linux ARM64, Intel Mac or 32-bit builds yet. See <a href="{{ site.baseurl }}/docs/install/">install and troubleshooting</a> for system requirements and startup guidance.</p>
    </div>
  </div>
</section>

<section class="pad soft">
  <div class="wrap">
    <div class="prose">
      <h2>System requirements</h2>
      <div class="table-wrap">
        <table>
          <thead><tr><th>System</th><th>Package</th><th>Minimum</th></tr></thead>
          <tbody>
            <tr><td>Linux x86-64</td><td><code>opensuite-x86_64.appimage</code></td><td>glibc 2.17 or newer; desktop with FUSE or AppImage extraction; about 2 GB of free disk space for runtime components</td></tr>
            <tr><td>macOS Apple Silicon</td><td><code>opensuite-macos-arm64.dmg</code></td><td>macOS 12 or later on Apple Silicon</td></tr>
            <tr><td>Windows x64</td><td><code>opensuite-windows-x64.zip</code></td><td>64-bit Windows 10 or 11</td></tr>
          </tbody>
        </table>
      </div>
      <p>Every package carries its own Java 25 runtime, scan engine and testing browser. You do not need a system Java installation, and no component is downloaded after installation.</p>

      <h2>Installation</h2>
      <h3>Linux</h3>
      <p>Make the AppImage executable and start it. In a file manager, right-click the file, open Properties, then the Permissions tab and tick <em>Allow executing file as a program</em>. Or use a terminal:</p>
      <pre class="copy"><code>f=opensuite-x86_64.appimage \
  &amp;&amp; wget https://github.com/scottsturrock/open-suite/releases/latest/download/$f \
  &amp;&amp; chmod +x $f \
  &amp;&amp; ./$f</code><button type="button" aria-label="Copy the commands">Copy</button></pre>
      <p>On distributions that restrict unprivileged user namespaces, the bundled browser needs Settings &gt; Tools &gt; Browser &gt; <em>Allow Open Suite's browser to run without a sandbox</em>.</p>

      <h3>macOS</h3>
      <p>Open the disk image and drag <strong>Open Suite</strong> to Applications. The app is signed ad hoc but not notarised, so the first launch may need <strong>System Settings &gt; Privacy &amp; Security &gt; Open Anyway</strong>. It starts normally after that.</p>

      <h3>Windows</h3>
      <p>Unpack the zip anywhere and run <code>OpenSuite.exe</code> in the <code>OpenSuite</code> folder. The program is not signed, so SmartScreen may ask once: choose <strong>More info</strong>, then <strong>Run anyway</strong>.</p>

      <h2>Verify your download</h2>
      <p>Downloads come from the <a href="https://github.com/scottsturrock/open-suite/releases">official GitHub releases</a>, where every asset lists a SHA-256 digest. When a release also includes a <code>SHA256SUMS</code> manifest, a CycloneDX SBOM or a build provenance attestation, verification steps for every platform are in <a href="{{ site.baseurl }}/docs/verify/">verify a download</a>.</p>

      <h2>Release notes and older releases</h2>
      <p>The <a href="https://github.com/scottsturrock/open-suite/releases">releases page</a> lists every version with its notes and all assets, including older builds. The <code>latest/download</code> links above always resolve to the newest release; check the tag on the releases page when you need a specific build. Updating and removing each format is covered in <a href="{{ site.baseurl }}/docs/update-uninstall/">update and uninstall</a>.</p>
    </div>
  </div>
</section>
