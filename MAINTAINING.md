# Maintaining Open Suite

Notes for building, releasing, and picking the project back up on a fresh clone.
For contributing changes, see [CONTRIBUTING.md](CONTRIBUTING.md); for the bundled
components and their licences, see [DEPENDENCIES.md](DEPENDENCIES.md) and
[CREDITS.md](CREDITS.md).

## Fresh clone: get a working tree

A clone has the source but not the large, fetched tools (they are gitignored).
Fetch them once:

```
./fetch-jdk.sh       # portable Temurin JDK into jdk/  (required for a portable AppImage)
./fetch-zap.sh       # OWASP ZAP scan engine into engine/
./fetch-browser.sh   # the testing browser into browser/  (required to package the AppImage)
```

Pinned versions live in `tools/versions`, the single source of truth; the fetch
scripts install those versions. Bump a line there as part of a release, then
re-run the matching fetch script.

## Build and run

```
./build.sh      # lean dev jar  -> dist/opensuite.jar
./run.sh        # launch the dev jar (auto HiDPI scale; ./run.sh 2 to force)
./test.sh       # run the test suite
```

A passing test run still prints some `ERROR` lines to standard error, from
cases that deliberately make something go wrong; they are not failures.
CONTRIBUTING.md says which they are.

## Roadmap

`ROADMAP.md` is generated, never edited by hand. Its single source is the registry
of not-yet-implemented features in `src/opensuite/ui/Unbuilt.java`, which also
drives the Roadmap tab under Discover.
After changing the registry, rebuild and regenerate the file:

```
./build.sh
java -cp build opensuite.ui.Unbuilt ROADMAP.md
```

Commit the regenerated file with the change, so the repository and the interface
never disagree about what is open.

## Release (the AppImage, the macOS disk image and the Windows zip)

All three files are built on GitHub from the pushed commit, so nothing large is
uploaded from the maintainer's machine.

Before releasing, check that nothing bundled is out of date:

```
tools/check-updates.sh    # engine and add-ons, Java runtime, vendored jars, browser pins
```

The same check runs every Monday on GitHub (the **Bundled components**
workflow). It fails, and opens an issue saying what it found, when the engine,
one of its add-ons, the Java runtime or a library is behind, when a browser pin
is older than the stable browser release, when a jar in `lib/` does not match
its pinned hash, or when a lookup could not be made. A new stable browser
comes out about every four weeks, so expect the browser pins to need moving
that often: pick the first snapshot at or after the stable release's branch
position for each platform, record the archives' sha256 in `tools/versions`
and in `BrowserInstaller.java`, and run the smoke tests.

Test a local build by hand (`./package-appimage.sh` makes
`dist/opensuite-x86_64.appimage`), commit and push, then:

```
./publish.sh <notes.md>               # drafts the release and starts the three builds
./publish.sh --publish <timestamp>    # makes the draft public once all three files are attached
```

- The first command names the release by the time (`20261019-085441`), makes it
  as a draft, and runs the **Linux app**, **macOS app** and **Windows app**
  workflows with that name. Each fetches the pinned JDK, engine and browser,
  packages its file with the release's name as the version the app shows, runs
  its end-to-end test (`tools/smoke-test-linux.sh`, `-macos.sh`, `-windows.ps1`:
  proxy over HTTP and HTTPS, a REST-started scan that must find a reflected XSS
  through the browser crawl, and no engine or browser left running once the app
  is killed) and attaches the file to the draft. A build that fails its test
  attaches nothing; look at the failure and run that workflow again.
- Each build prints its file's sha256 in its summary: put the three in the notes.
- The second command refuses while a file is missing, makes the release public
  and latest, and verifies that the permanent links
  `https://github.com/scottsturrock/open-suite/releases/latest/download/<file>`
  resolve to the new tag.

### The macOS app

A release carries the Mac disk image, `opensuite-macos-arm64.dmg`, built and
attached by the release steps above. To build one outside a release, build it
locally (below) or run the **macOS app** workflow (`.github/workflows/macos-app.yml`) by hand on
GitHub: on an Apple Silicon runner it fetches the pinned JDK, engine and
browser, runs `./package-macos.sh`, runs `tools/smoke-test-macos.sh` against the
app (proxy over HTTP and HTTPS, a REST-started scan that must find a reflected
XSS through the browser crawl, and no engine or browser left running once the
app is killed), and keeps `opensuite-macos-arm64.dmg` as a workflow artifact. Left
as it is, it never touches a release: download the artifact and attach it
yourself. Or name a release in the workflow's "release" box (a draft is fine)
and the tested image is attached to it straight from the runner. Set
`OPENSUITE_BUILD` to the release tag when packaging, so the app carries the same
build identifier as the AppImage.

To build it locally on an Apple Silicon Mac:

```
./fetch-zap.sh && ./fetch-browser.sh   # the Mac builds of the engine add-ons and Chromium
./package-macos.sh                       # -> dist/opensuite-macos-arm64.dmg
tools/smoke-test-macos.sh                # optional; turns on the REST API in your settings
```

The app is signed ad hoc, not with an Apple Developer ID, and is not notarised:
users allow the first start under System Settings > Privacy & Security > Open
Anyway. The Mac pins its own Chromium revision (`CHROMIUM_REVISION_MAC_ARM` in
`tools/versions`), because snapshots are not built for every revision on every
platform; bump it with the nearest `Mac_Arm` build to the Linux revision.

### The Windows app

The Windows zip, `opensuite-windows-x64.zip`, is built and attached by the
release steps above. To build one outside a release, build it in Git Bash on 64-bit Windows, or run the **Windows app** workflow
(`.github/workflows/windows-app.yml`) by hand on GitHub: it fetches the pinned
JDK, engine and browser, runs `./package-windows.sh`, runs
`tools/smoke-test-windows.ps1` against the app (proxy over HTTP and HTTPS, a
REST-started scan that must find a reflected XSS through the browser crawl, and
no engine or browser left running once the app is killed), and keeps
`opensuite-windows-x64.zip` as a workflow artifact. Left as it is, it never
touches a release: download the artifact, test it by hand and attach it
yourself. Or name a release in the workflow's "release" box (a draft is fine)
and the tested zip is attached to it straight from the runner.

To build it locally on Windows, in Git Bash:

```
./fetch-jdk.sh && ./fetch-zap.sh && ./fetch-browser.sh   # the Windows JDK and Chromium
./package-windows.sh                                      # -> dist/opensuite-windows-x64.zip
powershell -ExecutionPolicy Bypass -File tools/smoke-test-windows.ps1   # optional; turns on the REST API in your settings
```

The zip holds one folder, `OpenSuite`, with `OpenSuite.exe`, its Java runtime,
the release jar and the browser. Nothing is installed: it runs from wherever it
is unpacked. The program is not signed, so Windows SmartScreen asks once before
the first start (More info > Run anyway). Windows pins its own Chromium revision
(`CHROMIUM_REVISION_WINDOWS` in `tools/versions`), like the Mac.

Three things differ on Windows, each in one place in the code. There is no
shell for the engine's watchdog script, so `opensuite.engine.EngineGuardian`, a
small Java process, holds the lifeline instead and does the same clean-up. The
browser cannot be handed a private pipe, so Open Suite speaks to it over the
browser's own debugging socket, on this machine only, on a port the browser
picks. And the CA key is kept to its owner through the file's access list.

The icon, `icon/opensuite.ico`, is made from the PNGs in
`src/opensuite/ui/icons/`; make it again if they change.

## Critical: AppImage portability (glibc)

The AppImage must be built from the **portable Temurin JDK** in `jdk/`
(`./fetch-jdk.sh`), not the system JDK. Temurin is built on glibc 2.17, so the
packaged app runs across mainstream Linux. Building the runtime from a
bleeding-edge system JDK (for example on Kali, glibc 2.38) produces an AppImage
that quits before showing its window on older distributions such as Ubuntu LTS and
Debian stable, and fails the AppImageHub launch-and-screenshot test.

`build.sh`, `release.sh` and `package-appimage.sh` automatically prefer `jdk/` when
it is present, and `package-appimage.sh` fetches it if missing. Temurin ships
without `jmods`, so `package-appimage.sh` uses the JDK as the runtime image
directly rather than running `jlink`.

Verify portability after building: every binary in the AppImage should require no
newer than `GLIBC_2.17`:

```
dist/opensuite-x86_64.appimage --appimage-extract >/dev/null
find squashfs-root -type f \( -name '*.so*' -o -perm -u+x \) \
  -exec sh -c 'readelf -V "$1" 2>/dev/null | grep -oE "GLIBC_[0-9]+\.[0-9]+"' _ {} \; \
  | sort -V | tail -1
```

## How it fits together

A few parts are non-obvious and worth knowing before changing them.

**The scan engine runs as a separate process.** The release jar embeds the trimmed
OWASP ZAP engine as a resource (`/opensuite/engine/engine.zip`, put there by
`release.sh`). On first use `opensuite.engine.ZapEngine` extracts it once to
`~/.opensuite/engine`, then launches it **headless as its own Java process** using
the bundled runtime (`java.home/bin/java`). Open Suite never links ZAP in-process; it
drives it over ZAP's local HTTP API (`opensuite.engine.ZapApi`, e.g.
`http://127.0.0.1:8090`). This is why the bundled runtime must keep `bin/java` and
a full module set: the engine is a second JVM, not a library call.

**The engine is bound to the suite scope through a context.** Before each scan
job, `opensuite.engine.ZapScanner.applyScope` rebuilds one engine context
("Open Suite scope") from the current `Scope` rules, each rule turned into a
whole-URL regex by `Scope.Rule.urlRegex`, flags it as the engine's scope, and
starts the crawler, the AJAX crawler and the active scan inside it. The engine
refuses a seed outside the context and never requests or attacks anything the
context does not cover, so the excludes (logout pages and the like) and the
subdomain rule hold at the engine as well as in the suite. A scan that cannot
be bound to the scope fails rather than running unbounded. The engine's message
history is streamed into the logger by record type: its crawlers' pages become
`crawl` entries and feed the site map, its scanner's probes become `audit`
entries, and traffic it only relayed for the proxy is skipped because the proxy
recorded it already. The read position lives on the shared `ZapEngine`, so a
second scan carries on from where the first stopped.

**The testing browser is bundled in the release.** Scans that crawl with a
browser need it, so `package-appimage.sh` refuses to build without it and packs
it under `usr/lib/browser`. `opensuite.proxy.EmbeddedBrowser` uses the Chromium
found in the product `browser/` folder (populated by `fetch-browser.sh`; a plain
jar run without one offers an in-app download) or one already on the system `PATH`. It launches with an isolated
profile under `~/.opensuite/browser`, pointed at the proxy
(`--proxy-server=http://127.0.0.1:<port>`) and trusting the proxy CA, so TLS
interception works with nothing to configure. It is launched with its own window
class (`--class=opensuite-browser`), and `opensuite.proxy.BrowserDesktopEntry`
installs a hidden desktop entry plus an icon set under `~/.local/share` that the
desktop maps to that class. Panels that take the icon a window advertises
itself (XFCE, Cinnamon, most X11 taskbars) ignore that mapping, so
`opensuite.proxy.BrowserWindowIcon` also watches the browser process and rewrites
the `_NET_WM_ICON` property of every window of that class, through `xprop`, as
each one opens. Either way the taskbar shows Open Suite's own orange globe rather
than the browser vendor's logo; only windows of that class are ever touched.
The browser is launched with `--ozone-platform=x11` on purpose: from Chrome 140
it picks Wayland automatically on a Wayland desktop, and as a native Wayland
client it pushes its vendor icon to the compositor itself (Chrome 135+) and does
not carry the class, so nothing above would attach. Through XWayland it does.
The helper's activity is recorded in `~/.opensuite/browser/window-icon.log`.

**The project is chosen before the main window exists.** `Main` shows
`ProjectStartupDialog` with no owner, as a window of its own, and builds nothing
visible behind it; the main frame is shown once the dialog returns. One window at a
time means a startup window the desktop fails to draw cannot leave a locked main
window in front of the user.

**A scan of several sites is one task.** `ZapScanner.crawlAndAudit` starts the
engine's crawler on every site at once, sharing the scan's thread setting between
them, then gives each site its browser crawl in turn, in the order the crawls
ended, because the engine runs one browser crawl at a time. A site's audit starts
the moment its own crawling is over and runs beside the others' (`Audits`, at most
`AUDITS_AT_ONCE` together), sharing the thread setting between them. `core/SiteProgress` holds each site's status for the
task (saved with it), and the dashboard draws the Summary's site list, the card's
progress line and the site filter from it. A site the user skips is stopped where
it is; one nothing could be fetched from is marked failed and the rest go on.

**The memory figure is the whole of Open Suite, not the heap.** `core/MemoryUse` adds
the application's process, the engine's process tree, every other descendant process
(the browsers) and the engine's working folder when that folder is on a filesystem
held in memory (`tmpfs`). It reads proportional set size from `/proc`, so it is whole
on Linux only; elsewhere it falls back to the heap and the tooltip says so.

**An extension loaded at run time runs on a thread of its own.** A jar added under
Extensions > Installed is read, without being loaded, to find the one class that
implements `opensuite.core.ToolModule`. `extensions/ExtensionLoader` then gives it a
class loader of its own, which tries its own jar and the library folder before the
suite and takes `java.*` and `opensuite.*` from the suite, and a single thread,
`opensuite-ext-<name>`, and calls every method of it there. The shell and the context
never hold the extension's object, only `GuardedModule`. A listener an extension
registers is kept as a stand-in that offers each event to that thread from a queue of
256, so an extension cannot hold a suite thread; a listener that runs for five seconds
has the extension marked unresponsive, with new events paused until it is removed or
resumed. An extension's saved state is checked against the project file's list of
allowed classes when it is saved, since one class off that list keeps a project from
opening. The list of extensions is `~/.opensuite/extensions.tsv`. Remove unregisters
what the extension registered, interrupts its thread, waits five seconds and closes
its loader; a thread that will not stop is left running, with its loader kept and its
row kept to say so, until the thread has ended or the suite restarts.

**Buttons in a row are one size.** `Ui.sameSize` sizes a row of buttons alike, and
`Theme` sets every `JOptionPane` window to the same padding, with its buttons one
size at the right and the confirming answer last. Use these and do not size buttons
by hand.

**HiDPI scaling works by relaunching the JVM.** Java fixes `sun.java2d.uiScale` at
startup, so the UI scales uniformly only if the factor is set before any window is
built. `opensuite.ui.UiScale` picks the factor (the `-Dopensuite.scale` flag, else the
saved preference, else a value detected from the screen) and, when it differs from
the running JVM, relaunches a fresh JVM with the factor applied via
`JAVA_TOOL_OPTIONS`. Inside the AppImage that relaunch is avoided: `AppRun` calls
`Open Suite --print-scale` (a headless probe that prints the factor and exits) and
sets the scale up front, because relaunching would tear down the AppImage mount and
kill the app.

**A project file is one serialised object graph in a zip, and it is slimmed on the
way out.** `opensuite.ui.StateIO` writes format version 6: the history, scope,
settings, session state, organizer, issues, tool states and scan cards. Every
version from 1 still opens. On write, `StateIO.historyToSave` filters the history
by the `SaveOptions` (scope, tools) and calls `LogEntry.slim`: an entry tagged with
the audit tool (`ProjectOptions.AUDIT_TOOL`) is written with headers only unless
`project.keepAuditBodies` is set, and any body over `project.bodyCapKb` is cut;
both leave a marker and the full length on the entry, which the message editor
shows as a note. The live session is never changed by a save. In memory,
`MessageStore` caps audit traffic at `project.auditMemoryMb` (default 100 MB) and
drops the oldest probes past it; nothing from any other tool is ever dropped.
Settings, including these, travel in the file; `ProjectOptions` names the keys.

**Tiling and wlroots-family compositors need a toolkit hint.** Java's X11
toolkit assumes a reparenting window manager; under sway, i3, Hyprland, river,
dwl, bspwm and labwc, Swing windows paint blank white without
`_JAVA_AWT_WM_NONREPARENTING=1`. The JVM reads it from the environment at
startup, so both launchers (`AppRun` written by `package-appimage.sh`, and
`run.sh`) set it when `XDG_CURRENT_DESKTOP` names one of those and the caller
has not set it already. The in-app scale relaunch inherits the environment.

**The engine carries one add-on of our own.** `engine-addon/` is a small OWASP ZAP
add-on, built by `tools/build-gate.sh` into the engine's add-on folder whenever
`build.sh` finds an engine to compile it against. It does what the engine's API
cannot: it holds a scan's requests while the scan is paused or its session is being
restored, puts the scan's session on the requests it lets through, lists the alerts
raised since a given one, reports which rule an audit has started on which
address (the Audit items table is drawn from that), and lists the requests recorded
since a given one. That last view exists because the engine's own listing reads its
whole history on every call and fails outright at the first record it cannot read
back, which an audit rule produces now and then; the Logger and the request counts
then stopped for the rest of the scan. Its version is
`OPENSUITE_GATE_VERSION` in `tools/versions` and is part of the add-on's file name.
Raise it whenever the add-on's source changes: an engine unpacked by an earlier
release is replaced only when the set of add-on files differs. The application
asks the engine for the version (`ZapApi.gateVersion`) and does without a feature
the add-on in front of it does not have. The parts of the add-on with no engine in
them (`GateRules`, `RuleSteps`) are compiled into the test suite by `test.sh`.

**The build identifier is the jar manifest version.** `release.sh` stamps
`Implementation-Version` with the UTC build timestamp; `opensuite.ui.Main.VERSION`
reads it back (a dev build reports `dev`). It appears in the title bar and About
box, and it is the release tag.

## Known limitations and scope

- **Linux x86_64, Apple Silicon macOS and 64-bit Windows only.** The release is an x86_64 Linux
  AppImage, an arm64 macOS disk image and an x64 Windows zip. There are no Intel Mac or Linux ARM builds. The code is
  portable Java, but the packaging, the bundled runtime and the browser are
  pinned per platform.
- **The AppImage requires glibc 2.17 or newer** (see above), which covers
  mainstream distributions from roughly 2014 onward.
- **The testing browser is part of the release**, inside the AppImage. On systems
  that restrict unprivileged user namespaces (recent Ubuntu), it starts only once
  Settings > Tools > Browser > "Allow Open Suite's browser to run without a sandbox" is ticked.
- **Local state lives in `~/.opensuite/`** (the extracted engine, the browser
  profile, saved settings). Deleting it returns the app to first-run behaviour.

## Where things are

- `src/opensuite/` - application source (Java)
- `engine-addon/` - Open Suite's own add-on for the scan engine
- `tests/` - the test suite, run by `./test.sh`
- `icon/opensuite.svg`, `src/opensuite/ui/icons/` - the logo (README, launcher, app window)
- `docs/` - the GitHub Pages site (`index.md`) and README screenshots (`images/`)
- `tools/versions` - pinned versions of the JDK, ZAP engine, testing browser and vendored libraries
- `lib/` - vendored compile-time libraries (BouncyCastle, Brotli decoder)
