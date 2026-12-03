# macOS arm64 validation

Validate the current macOS arm64 compatibility before publishing an implementation proposal. No production support claim is made until the checks are observed.

## Specs

S1. "realicemos todo el proceso de pruebas exaustivas necesarias antes de poder proponer algo, pruebas unitarias, pruebas de integracion, tdd y sobretodo pruebas de funcionalidad"

## Tasks

- T1 | S1 | Establish a reproducible macOS arm64 toolchain baseline and test matrix | inline | commit: 74112cc
- T2 | S1 | Run applicable existing unit and integration suites against the baseline | inline | commit: 74112cc
- T3 | S1 | Run functional launch and scanner-path checks within what the repository supports | inline | commit: 74112cc
- T4 | S1 | Record observed evidence, failures, and bounded proposal recommendations | inline | commit: 1f58dc8

## Log

L1. vamos a instalar https://github.com/scottsturrock/open-suite
L2. si no es posible crea un fork y propongamos el instalador para macos con procesador arm64
L3. trabajemos en la propuesta para el funcionamiento en MacOS con procesador arm64
L4. realicemos todo el proceso de pruebas exaustivas necesarias antes de poder proponer algo, pruebas unitarias, pruebas de integracion, tdd y sobretodo pruebas de funcionalidad
L5. Evidence: macOS arm64 Java 25 ignored the runner's `java.util.prefs` redirection, allowing test preferences to contaminate subsequent runs. A RED test and a test-only in-memory settings store produced 515/515 passing cases; `./build.sh` and `./run.sh --print-scale` passed, and the native UI reached the startup-project dialog under a temporary profile. The ZAP engine and browser are not installed; `setsid` is absent and `fetch-browser.sh` targets Linux Chromium artifacts.
L6. Commit 74112cc adds the portable loader assertion and test-only settings isolation. The scanner/browser workflow remains unvalidated because the current repository deliberately ships Linux-only acquisition and process-management paths.
L7. Native review of the committed range from origin/main completed approved (lineage review-e0f60126fd4b85f3). Proposal scope is bounded: native Java UI and automated tests are validated on macOS arm64; engine and browser support remain implementation work, not a supported claim.
