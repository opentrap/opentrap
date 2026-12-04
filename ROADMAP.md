# Roadmap

Open Suite is developed in the open. Each feature below is present in the interface but not yet implemented. To implement one, open a pull request on [the main project](https://github.com/scottsturrock/open-suite). Accepted work is merged with full credit. To discuss a feature or request prioritisation, [open an issue](https://github.com/scottsturrock/open-suite/issues).

Reference codes are stable: quote one in an issue or pull request title. Large features are split so that each entry can be completed independently.

This file is generated from the registry in `src/opensuite/ui/Unbuilt.java`, which also drives the Roadmap tab under Discover; do not edit it by hand.

## Extensions

| Feature | Reference |
|---|---|
| Installed > Python and Ruby extensions | `OT-EXT-RUNTIMES` |
| Store > Installing an add-on from inside the suite | `OT-EXT-STORE` |
| Custom scan checks > Running saved checks during an audit | `OT-EXT-SCANCHECK` |
| Script library > Running saved scripts from the tools | `OT-EXT-SCRIPTS` |

## Decoder

| Feature | Reference |
|---|---|
| Encoding as brotli | `OT-DECODER-BROTLI` |

## Scan configuration

All of these are on one page: Dashboard > New scan > Scan configuration, with Custom chosen in the list. Each entry names the page in the list on the left, then the section. The controls are there but greyed out. In the code the page is `src/opensuite/dashboard/ScanConfigPanel.java`, and its `notYet(...)` call lists the greyed controls.

| Feature | Reference |
|---|---|
| API crawling > Test common GraphQL endpoints | `OT-SCAN-GRAPHQL-COMMON` |
| API crawling > Switching API definitions, SOAP WSDL and GraphQL introspection off | `OT-SCAN-API-SWITCHES` |
| Crawl behaviour > Crawl strategy, and Crawl speed under View advanced settings | `OT-SCAN-CRAWL-STRATEGY` |
| Crawl behaviour > Handling repeated timeouts during crawl | `OT-SCAN-CRAWL-TIMEOUTS` |
| Insertion points strategy > Array insertion points | `OT-SCAN-POINTS-ARRAY` |
| Insertion points strategy > Insertion point limits | `OT-SCAN-POINTS-LIMIT` |
| Scan checks > Applying the ticked checks to this scan only | `OT-SCAN-CHECKS` |
| Audit behaviour > Handling repeated timeouts during audit | `OT-SCAN-AUDIT-TIMEOUTS` |
| Insertion points strategy > Nested insertion points | `OT-SCAN-POINTS-NESTED` |
| Login behaviour > Authenticated crawl only, and Testing login functions | `OT-SCAN-LOGIN` |
| Discovery logic > Maximum items to request from site map, and Maximum hidden links to follow | `OT-SCAN-DISCOVERY-LIMITS` |
| Insertion points strategy > Set insertion point types > Parameter name | `OT-SCAN-POINTS-NAME` |
| Audit behaviour > Audit strategy (the four tick boxes), and Issue noise reduction | `OT-SCAN-AUDIT-STRATEGY` |
| Insertion points strategy > Handling frequent insertion points | `OT-SCAN-POINTS-FREQUENT` |
| Insertion points strategy > Payload relocation rules | `OT-SCAN-POINTS-RELOCATE` |
| Browser behaviour > Out-of-scope resources, and Read timeout for site resources | `OT-SCAN-BROWSER` |
| Discovery logic > Click all pointer clickable elements, and Application uses fragments for routing | `OT-SCAN-CLICKS` |
| JavaScript analysis > Static analysis, missing site resources and the two time limits | `OT-SCAN-JAVASCRIPT` |

23 open items.
