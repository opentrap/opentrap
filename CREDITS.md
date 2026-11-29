# Icon credits

The Open Suite application icon (`icon/opensuite.svg`, the wordmark and the
rasterised copies under `src/opensuite/ui/icons/`) is the project's own drawing:
a cloud in two tones, dark grey on the left and orange on the right. It is
released under the same licence as the rest of the project.

# Bundled tools

Open Suite drives these external tools, fetched on demand into the product rather
than packed into the jar:

- **OWASP ZAP** (Zed Attack Proxy), by the ZAP dev team / Checkmarx, licensed
  Apache 2.0. Source: https://github.com/zaproxy/zaproxy. Open Suite runs ZAP with
  no user interface, as a headless scan engine on the loopback: its crawler
  (spider) and active-scan rules power Open Suite's crawl and audit, and its
  findings are mapped into Open Suite's own issue model and shown in Open Suite's UI.
  Nothing of ZAP's interface is shown to the user. The engine is fetched by
  `fetch-zap.sh`. Apache 2.0 is compatible with Open Suite's AGPL-3.0 licence.
- **Chromium**, the embedded testing browser, BSD-licensed open-source build,
  fetched by `fetch-browser.sh`, or by the application itself the first time
  the browser is opened on a machine that has none.

# Organisation logos

The logos in the "Supporting software freedom" section are each organisation's
own mark, shown to credit and link to them. Trademarks remain the property of
their respective owners.

- **Electronic Frontier Foundation**, **Software Freedom Conservancy** and the
  **Free Software Foundation** logos are each organisation's own, from their
  websites.
- The **Open Source Initiative** keyhole is from Wikimedia Commons, licensed
  CC BY 2.5.
- The **Free Software Foundation Europe** logo is from Wikimedia Commons, by
  FSFE, licensed CC BY-SA 3.0.

# Contributors

Open Suite is built by its community, and every contribution is credited. The
list of contributors and issue reporters lives in
[CONTRIBUTORS.md](CONTRIBUTORS.md), which is the single place it is kept.
