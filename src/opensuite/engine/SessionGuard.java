package opensuite.engine;

import opensuite.core.Debug;
import opensuite.core.HttpService;
import opensuite.core.ScanTask;
import opensuite.core.SuiteContext;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Keeps one scan logged in. It gives the engine the session's headers for the
 * scan's targets, watches the session while the scan runs, and takes the
 * headers away again when the scan is over.
 *
 * <p>While the scan runs it does two things on a timer. It looks at what the
 * browser has sent through the proxy since it last looked, and takes up a
 * newer cookie or token. And it sends the session check: when that stops
 * answering as a logged-in request does, a scan that logs in by itself logs
 * in again, and a scan that rides on the browser's session is paused with a
 * note asking for a new login, and resumed as soon as there is a working
 * session to use.
 */
public final class SessionGuard {

    private static final int EVERY_MS = 8000, WAITING_MS = 3000;

    private final SuiteContext ctx;
    private final ZapApi api;
    private final ScanAuth auth;
    private final ScanTask task;
    private final Set<String> sites = new LinkedHashSet<>();
    private final List<HttpService> services = new ArrayList<>();
    private final String rulePrefix;

    private volatile List<ScanAuth.Header> live = new ArrayList<>();
    private final List<String> rules = new ArrayList<>();
    private volatile boolean pausedHere;
    private volatile Thread watcher;
    private volatile boolean ended;
    private int lastSeen;
    private int failures, logins;

    public SessionGuard(SuiteContext ctx, ZapApi api, ScanAuth auth, List<ZapScanner.Seed> seeds, ScanTask task) {
        this.ctx = ctx;
        this.api = api;
        this.auth = auth == null ? new ScanAuth() : auth;
        this.task = task;
        this.rulePrefix = "Open Suite scan " + task.number + " header ";
        for (ZapScanner.Seed s : seeds) if (sites.add(s.service().url())) services.add(s.service());
        // A session header for a site other than a seed (an API on its own host) brings that site in.
        for (ScanAuth.Header h : this.auth.headers) if (!h.site().isEmpty()) sites.add(h.site());
    }

    /** True when the scan was paused by the guard, not by the user. */
    public boolean waitingForLogin() { return pausedHere; }

    /** The headers the scanner is sending now. */
    public List<ScanAuth.Header> headers() { return new ArrayList<>(live); }

    /**
     * Patterns for the links that end a session, for the scan to leave alone:
     * one for each site, matched against the whole address.
     */
    public List<String> logoutPatterns() {
        List<String> out = new ArrayList<>();
        if (auth.mode == ScanAuth.Mode.NONE || !auth.skipLogout) return out;
        for (String site : sites)
            out.add("(?i)" + regex(site) + "/[^?#]*(log[-_]?out|sign[-_]?out|log[-_]?off|sign[-_]?off)[^?#]*(\\?.*)?");
        return out;
    }

    /**
     * Set the scan up: log in when the scan does that itself, hand the headers
     * to the engine, settle on a session check, and start watching. Throws
     * when the scan was to be logged in and cannot be, because a scan that
     * only looks authenticated is worse than one that stops.
     */
    public void begin() throws Exception {
        if (auth.isEmpty()) return;
        clearStale();
        if (auth.mode == ScanAuth.Mode.CREDENTIALS) {
            if (auth.login == null) auth.login = LoginFlow.fromHistory(ctx.store().all(), sites, auth.username, auth.password);
            if (auth.login == null && !services.isEmpty()) auth.login = LoginFlow.detect(services.get(0), "/");
            if (auth.login == null) throw new Exception("no login form was found at the target. Log in once in the browser, "
                    + "so the login is in the proxy history, or use the browser's session instead");
            task.log("Logging in as " + auth.username + " with " + auth.login.describe());
            LoginFlow.Result r = LoginFlow.login(auth.login, auth.username, auth.password);
            if (!r.ok()) throw new Exception("could not log in: " + r.detail());
            live = new ArrayList<>(r.headers());
            if (auth.check == null && r.landing() != null) {
                // The page a login lands on is the natural test of the session.
                String host = auth.login.service.host() + (auth.login.service.defaultPort() ? "" : ":" + auth.login.service.port());
                ScanAuth.Check c = new ScanAuth.Check(auth.login.service, new opensuite.core.HttpMessage(opensuite.core.Bytes.bytes(
                        "GET " + r.landing() + " HTTP/1.1\r\nHost: " + host + "\r\nAccept: */*\r\n\r\n")), 200);
                if (ScanAuth.distinguishes(c, sent(live)).startsWith("Good")) auth.check = c;
            }
        } else if (auth.mode == ScanAuth.Mode.BROWSER) {
            live = new ArrayList<>(auth.headers);
            if (live.isEmpty()) throw new Exception("the browser's session was chosen but no header of it is ticked");
        }
        lastSeen = opensuite.core.LogEntry.peekCounter();
        if (auth.mode != ScanAuth.Mode.NONE && auth.check == null) {
            for (ScanAuth.Check c : ScanAuth.candidates(ctx.store().all(), sites, 6)) {
                if (ScanAuth.distinguishes(c, sent(live)).startsWith("Good")) { auth.check = c; break; }
            }
        }
        apply();
        task.log("Scanning with " + auth.describe() + "; only the scanner's requests carry it");
        if (auth.mode != ScanAuth.Mode.NONE) {
            if (auth.check != null) {
                task.log("Session check: " + auth.check.label());
                ScanAuth.Verdict v = ScanAuth.run(auth.check, sent(live));
                if (!v.loggedIn()) {
                    if (auth.mode == ScanAuth.Mode.CREDENTIALS) throw new Exception("logged in, but the session check " + v.detail());
                    pause("The session is not logged in (the check " + v.detail() + ")");
                }
            } else {
                task.log("No session check could be found, so the scan cannot tell if the session ends. "
                        + "Choose one under Application login to be told.");
            }
        }
        ctx.taskChanged(task);
        Thread t = new Thread(this::watch, "scan-session-" + task.number);
        t.setDaemon(true);
        watcher = t;
        t.start();
    }

    /** Everything the scanner sends: the typed headers, then the session's. */
    private List<ScanAuth.Header> sent(List<ScanAuth.Header> session) {
        List<ScanAuth.Header> all = new ArrayList<>(auth.extra);
        all.addAll(session);
        return all;
    }

    /** Take the headers off the engine and stop watching. */
    public void end() {
        ended = true;
        if (pausedHere) task.setNote("");
        Thread t = watcher;
        if (t != null) t.interrupt();
        synchronized (rules) {
            for (String r : rules) { try { api.removeScanHeader(r); } catch (Exception ignored) { } }
            rules.clear();
        }
        try { api.setSpiderAcceptCookies(true); } catch (Exception ignored) { }
    }

    /** Rules left behind by a scan of this number in an engine that outlived it. */
    private void clearStale() throws Exception {
        List<String> known;
        try {
            known = api.scanHeaderRules();
        } catch (Exception e) {
            throw new Exception("the scan engine did not answer when asked for its header rules (" + e.getMessage() + ")");
        }
        for (String r : known) if (r != null && r.startsWith(rulePrefix)) api.removeScanHeader(r);
    }

    /** Give the engine the current headers, replacing the ones it had for this scan. */
    private void apply() throws Exception {
        synchronized (rules) {
            for (String r : rules) { try { api.removeScanHeader(r); } catch (Exception ignored) { } }
            rules.clear();
            boolean cookie = false;
            int n = 0;
            List<ScanAuth.Header> all = new ArrayList<>(auth.extra);
            all.addAll(live);   // the session's value wins over a typed header of the same name
            java.util.Map<String, ScanAuth.Header> bySiteAndName = new java.util.LinkedHashMap<>();
            for (ScanAuth.Header h : all) {
                for (String site : h.site().isEmpty() ? sites : Set.of(h.site()))
                    bySiteAndName.put(site + "\n" + h.name().toLowerCase(java.util.Locale.ROOT), new ScanAuth.Header(site, h.name(), h.value()));
            }
            for (ScanAuth.Header h : bySiteAndName.values()) {
                String name = rulePrefix + (++n);
                api.addScanHeader(name, regex(h.site()) + "(/.*)?", h.name(), h.value());
                rules.add(name);
                if (h.name().equalsIgnoreCase("cookie")) cookie = true;
            }
            // The crawler would otherwise put the cookies it is sent over the session's.
            if (cookie) api.setSpiderAcceptCookies(false);
        }
    }

    private void watch() {
        while (!ended && !task.cancelled() && task.state() != ScanTask.State.FINISHED) {
            try {
                Thread.sleep(pausedHere ? WAITING_MS : EVERY_MS);
            } catch (InterruptedException e) {
                return;
            }
            if (ended || task.cancelled() || task.state() == ScanTask.State.FINISHED) return;
            try {
                step();
            } catch (Exception e) {
                Debug.log("scan session watch failed: " + e);
            }
        }
    }

    /** One look at the browser and one session check. */
    void step() throws Exception {
        if (auth.mode == ScanAuth.Mode.BROWSER && auth.follow) {
            int upTo = opensuite.core.LogEntry.peekCounter();
            if (upTo > lastSeen) {
                List<ScanAuth.Header> newer = ScanAuth.capture(ctx.store().all(), sites, lastSeen);
                lastSeen = upTo;
                List<ScanAuth.Header> merged = ScanAuth.merged(live, newer);
                if (merged != null) {
                    // While waiting for a login, only a session that works is taken up.
                    if (auth.check == null || !pausedHere || ScanAuth.run(auth.check, sent(merged)).loggedIn()) {
                        live = merged;
                        apply();
                        if (!pausedHere) task.log("The browser has a newer session; the scanner is using it now");
                    }
                }
            }
        }
        if (auth.check == null || auth.mode == ScanAuth.Mode.NONE) return;
        // Resumed by hand while waiting: the user has taken over, so start counting afresh.
        if (pausedHere && task.state() == ScanTask.State.RUNNING) { pausedHere = false; failures = 0; task.setNote(""); }
        ScanAuth.Verdict v = ScanAuth.run(auth.check, sent(live));
        if (v.loggedIn()) {
            failures = 0;
            logins = 0;
            if (pausedHere && task.state() == ScanTask.State.PAUSED) {
                pausedHere = false;
                task.setNote("");
                task.setState(ScanTask.State.RUNNING);
                task.log("The session is working again: scan resumed");
                ctx.alert("scanner", "Scan " + task.number + " has a working session again and has resumed");
                ctx.taskChanged(task);
            } else if (pausedHere) {
                pausedHere = false;
            }
            return;
        }
        if (pausedHere) return;                       // still waiting for the login
        if (task.state() == ScanTask.State.PAUSED) return;   // paused by the user: say nothing
        if (++failures < 2) return;                   // one bad answer may be the target hiccupping
        if (auth.mode == ScanAuth.Mode.CREDENTIALS && logins < 3) {
            logins++;
            task.log("The session has ended (the check " + v.detail() + "): logging in again");
            LoginFlow.Result r = LoginFlow.login(auth.login, auth.username, auth.password);
            if (r.ok()) {
                live = new ArrayList<>(r.headers());
                apply();
                failures = 0;
                task.log("Logged in again as " + auth.username);
                ctx.taskChanged(task);
                return;
            }
            task.log("Logging in again failed: " + r.detail());
            if (logins < 3) return;
        }
        pause("The session has ended (the check " + v.detail() + ")");
    }

    private void pause(String why) {
        pausedHere = true;
        task.setNote("Waiting for login");
        task.setState(ScanTask.State.PAUSED);
        String what = auth.mode == ScanAuth.Mode.CREDENTIALS
                ? why + " and logging in again did not work. Paused: resume the scan once the login works."
                : why + ". Paused: log in again in the browser and the scan resumes by itself.";
        task.log(what);
        ctx.alert("scanner", "Scan " + task.number + ": " + what);
        ctx.taskChanged(task);
    }

    /** A literal as a regular expression. */
    static String regex(String literal) {
        StringBuilder sb = new StringBuilder();
        for (char c : literal.toCharArray()) {
            if (!Character.isLetterOrDigit(c) && c != '/' && c != ':' && c != '-' && c != '_') sb.append('\\');
            sb.append(c);
        }
        return sb.toString();
    }
}
