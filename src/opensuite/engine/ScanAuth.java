package opensuite.engine;

import opensuite.core.HttpClient;
import opensuite.core.HttpMessage;
import opensuite.core.HttpService;
import opensuite.core.LogEntry;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * How a scan stays logged in. The scanner's requests are given the headers of a
 * working session (its cookies, its token) and nothing else in the suite is:
 * browsing, Repeater and the other tools send what they always sent.
 *
 * <p>The headers come from one of two places. In {@link Mode#BROWSER} they are
 * the ones the user's own browsing through the proxy carried, picked out of
 * the proxy history, so any login a person can do in a browser works. In
 * {@link Mode#CREDENTIALS} the suite logs in itself with a username and a
 * password and uses what the application hands back, which lets a scan log in
 * again unattended. Either way a session check, one request that only works
 * when logged in, tells the scan when the session has ended.
 */
public final class ScanAuth {

    public enum Mode { NONE, BROWSER, CREDENTIALS }

    /**
     * One header the scanner sends. {@code site} is the service it belongs to,
     * as {@link HttpService#url()} gives it, or empty for every target.
     */
    public record Header(String site, String name, String value) {
        public String key() { return site + "\n" + name.toLowerCase(Locale.ROOT); }
    }

    /**
     * A request that answers one way when logged in and another when not. It
     * remembers both answers, so a later answer can be told to be one, the
     * other, or neither.
     */
    /**
     * The names of form fields that carry a fresh token on every request, for
     * the scanner to refresh before each test. The engine knows the usual
     * names already; these are any others this application uses.
     */
    public List<String> formTokens = new ArrayList<>();

    /** The token names the engine knows without being told. A field whose name contains one of them is covered. */
    static final List<String> USUAL_TOKENS = List.of("anticsrf", "csrftoken", "__requestverificationtoken", "csrfmiddlewaretoken",
            "authenticity_token", "owasp_csrftoken", "anoncsrf", "csrf_token", "_csrf", "_csrfsecret", "__csrf_magic", "csrf", "_token");

    private static final java.util.regex.Pattern HIDDEN_INPUT = java.util.regex.Pattern.compile(
            "(?is)<input\\b[^>]*\\btype\\s*=\\s*[\"']?hidden\\b[^>]*>");
    private static final java.util.regex.Pattern NAME_ATTR = java.util.regex.Pattern.compile(
            "(?is)\\bname\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))");

    /**
     * The hidden fields of forms seen at these sites whose names the engine
     * would not take for a token by itself: what to offer when asked which
     * fields might be tokens. Nothing is guessed about what a field is for.
     */
    public static List<String> hiddenFields(List<LogEntry> history, Set<String> sites, int limit) {
        List<String> out = new ArrayList<>();
        for (int i = history.size() - 1, looked = 0; i >= 0 && looked < 5000 && out.size() < limit; i--, looked++) {
            LogEntry e = history.get(i);
            try {
                if (e.service() == null || !sites.contains(e.service().url()) || e.response() == null) continue;
                String body = e.response().bodyText();
                if (body == null || body.indexOf("<input") < 0 && body.indexOf("<INPUT") < 0) continue;
                java.util.regex.Matcher m = HIDDEN_INPUT.matcher(body);
                while (m.find() && out.size() < limit) {
                    java.util.regex.Matcher n = NAME_ATTR.matcher(m.group());
                    if (!n.find()) continue;
                    String name = n.group(1) != null ? n.group(1) : n.group(2) != null ? n.group(2) : n.group(3);
                    if (name == null || name.isBlank() || out.contains(name)) continue;
                    String low = name.toLowerCase(java.util.Locale.ROOT);
                    boolean usual = false;
                    for (String u : USUAL_TOKENS) if (low.contains(u)) { usual = true; break; }
                    if (!usual) out.add(name);
                }
            } catch (RuntimeException ignored) { }
        }
        return out;
    }

    public static final class Check {
        public HttpService service;
        public HttpMessage request;
        /** The status a logged-in answer has. */
        public int status = 200;
        /** Text only a logged-in answer contains, or empty. */
        public String text = "";
        /** Text only a logged-out answer contains, or empty. */
        public String outText = "";
        /** The length a logged-in answer has, or -1 when the status is enough. */
        public int length = -1;
        /** The logged-out answer, as seen when the check was tried without the session; -1 until then. */
        public int outStatus = -1, outLength = -1;
        public String outLocation = "";
        /** What trying it on the application showed, in words, and whether that makes it fit to use. */
        public String measured = "";
        public boolean usable;
        /** The session headers it was found to depend on, as {@link Header#key()} gives them. */
        public final Set<String> needs = new java.util.LinkedHashSet<>();

        public Check() {}
        public Check(HttpService service, HttpMessage request, int status) {
            this.service = service; this.request = request; this.status = status;
        }

        public String label() {
            if (service == null || request == null) return "";
            return request.method() + " " + service.url() + request.requestTarget() + " answers " + status
                    + (text.isEmpty() ? "" : " containing \"" + text + "\"");
        }
    }

    /**
     * What an answer to a check says. {@code UNKNOWN} is an answer that is
     * neither: the target failing, or a page like nothing seen before. Only
     * {@code OUT} is a reason to act.
     */
    public enum State { IN, OUT, UNKNOWN }

    /** What a check found. */
    public record Verdict(State state, int status, int length, String location, String detail) {
        public boolean loggedIn() { return state == State.IN; }
    }

    public Mode mode = Mode.NONE;
    /** The session's headers: ticked in the wizard, or returned by a login. */
    public final List<Header> headers = new ArrayList<>();
    /** Headers typed in by hand, sent as well whatever the mode. */
    public final List<Header> extra = new ArrayList<>();
    /** Take up a newer session when the browser gets one while the scan runs. */
    public boolean follow = true;
    /** The session checks the user settled on, or empty to have them worked out when the scan starts. */
    public final List<Check> checks = new ArrayList<>();
    /** Leave links that log out alone. */
    public boolean skipLogout = true;
    /** The browser's session was asked for, but there was none to use: the scan runs logged out and must say so. */
    public boolean sessionMissing;
    /** Leave alone addresses that repeat themselves, which is a crawl going round in a loop. Holds whether or not the scan logs in. */
    public boolean skipLoops = true;
    /** Addresses the scan leaves alone as well, one pattern each; * stands for anything. */
    public final List<String> avoid = new ArrayList<>();
    /** Cookies the user unticked, as site, a line break, and the cookie's name: never sent, even when the browser sends them later. */
    public final Set<String> dropCookies = new java.util.LinkedHashSet<>();
    /** Watch the session while the scan runs. Off, the session is never checked and the scan never pauses for it. */
    public boolean monitor = true;
    /** Pause the scan when the session ends; off, the scan carries on and only says so. */
    public boolean pauseOnLoss = true;
    /** Text that proves an answer is a logged-in one, and text that proves it is a logged-out one; either may be empty. */
    public String inProof = "", outProof = "";
    /** Have a check found for each of the session's headers, so one ending is not hidden by another still working. */
    public boolean checkEach = true;
    public String username = "", password = "";
    /** The page to log in at, or empty to find it when the scan starts. */
    public String loginUrl = "";
    /** Log in again by itself when the session ends. */
    public boolean relogin = true;

    /** True when the scan sends nothing of its own: no session and no extra headers. */
    public boolean isEmpty() {
        return mode == Mode.NONE && extra.isEmpty();
    }

    /** A line for the task's event log. */
    public String describe() {
        String extras = extra.isEmpty() ? "" : " and " + extra.size() + " extra header(s)";
        return switch (mode) {
            case BROWSER -> "the browser's session (" + names(headers) + ")" + extras;
            case CREDENTIALS -> "a login as " + username + extras;
            case NONE -> extra.isEmpty() ? "no login" : extra.size() + " extra header(s)";
        };
    }

    private static String names(List<Header> hs) {
        java.util.Set<String> n = new java.util.LinkedHashSet<>();
        for (Header h : hs) n.add(h.name());
        return n.isEmpty() ? "no headers" : String.join(", ", n);
    }

    public ScanAuth copy() {
        ScanAuth a = new ScanAuth();
        a.mode = mode; a.headers.addAll(headers); a.extra.addAll(extra); a.follow = follow;
        a.checks.addAll(checks); a.skipLogout = skipLogout; a.skipLoops = skipLoops; a.sessionMissing = sessionMissing; a.username = username; a.password = password;
        a.avoid.addAll(avoid); a.dropCookies.addAll(dropCookies); a.monitor = monitor; a.pauseOnLoss = pauseOnLoss; a.inProof = inProof; a.outProof = outProof;
        a.checkEach = checkEach; a.loginUrl = loginUrl; a.relogin = relogin;
        return a;
    }

    // ------------------------------------------------- picking out a session

    /** Whether a request header is one that carries a session or a credential. */
    public static boolean isAuthHeader(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.equals("cookie") || n.equals("authorization")) return true;
        if (n.startsWith("proxy-") || n.startsWith("sec-") || n.startsWith("accept") || n.startsWith("content-")) return false;
        if (n.equals("www-authenticate") || n.equals("origin") || n.equals("referer")) return false;
        return n.contains("token") || n.contains("api-key") || n.contains("apikey") || n.contains("api_key")
                || n.contains("auth") || n.contains("session") || n.contains("csrf") || n.contains("xsrf");
    }

    /** How far back in the proxy history a session is looked for. */
    private static final int LOOK_BACK = 3000;

    /**
     * The session the browser is using with each of the sites: the newest
     * value of every session header its requests through the proxy carried.
     * Cookies are merged across requests, the newest value of each winning, so
     * a cookie the browser sends only to some paths is not lost.
     *
     * @param history the message store's entries, oldest first
     * @param sites   the services to look at, as {@link HttpService#url()} gives them
     * @param after   only entries numbered above this are read (0 for all)
     */
    public static List<Header> capture(List<LogEntry> history, Collection<String> sites, int after) {
        Map<String, Header> found = new LinkedHashMap<>();
        Map<String, Map<String, String>> cookies = new LinkedHashMap<>();
        int looked = 0;
        for (int i = history.size() - 1; i >= 0 && looked < LOOK_BACK; i--) {
            LogEntry e = history.get(i);
            if (e.number() <= after) break;
            if (!"proxy".equals(e.tool()) || e.service() == null) continue;
            String site = e.service().url();
            if (!sites.contains(site)) continue;
            looked++;
            HttpMessage req;
            try { req = e.request(); } catch (RuntimeException ex) { continue; }
            if (req == null) continue;
            absorb(site, req, found, cookies);
        }
        return gathered(found, cookies);
    }

    /** The same, from the requests a browser made while the engine logged in with it, oldest first. */
    static List<Header> captureFrom(List<EngineLogin.Seen> seen) {
        Map<String, Header> found = new LinkedHashMap<>();
        Map<String, Map<String, String>> cookies = new LinkedHashMap<>();
        for (int i = seen.size() - 1; i >= 0; i--) absorb(seen.get(i).service().url(), seen.get(i).request(), found, cookies);
        return gathered(found, cookies);
    }

    /** Take a request's session headers in; called newest request first, so what is already there is newer. */
    private static void absorb(String site, HttpMessage req, Map<String, Header> found, Map<String, Map<String, String>> cookies) {
        for (String line : req.headerLines()) {
            int c = line.indexOf(':');
            if (c <= 0) continue;
            String name = line.substring(0, c).trim(), value = line.substring(c + 1).trim();
            if (value.isEmpty() || !isAuthHeader(name)) continue;
            if (name.equalsIgnoreCase("cookie")) {
                Map<String, String> jar = cookies.computeIfAbsent(site, k -> new LinkedHashMap<>());
                for (Map.Entry<String, String> ck : parseCookies(value).entrySet()) jar.putIfAbsent(ck.getKey(), ck.getValue());
            } else {
                Header h = new Header(site, name, value);
                found.putIfAbsent(h.key(), h);
            }
        }
    }

    private static List<Header> gathered(Map<String, Header> found, Map<String, Map<String, String>> cookies) {
        List<Header> out = new ArrayList<>();
        for (Map.Entry<String, Map<String, String>> s : cookies.entrySet())
            if (!s.getValue().isEmpty()) out.add(new Header(s.getKey(), "Cookie", cookieHeader(s.getValue())));
        out.addAll(found.values());
        return out;
    }

    /**
     * The headers of {@code current} brought up to date with {@code newer}: a
     * header the browser has since sent with another value takes that value,
     * and cookies are merged name by name. Headers the user did not choose
     * are not added. Returns null when nothing changed.
     */
    public static List<Header> merged(List<Header> current, List<Header> newer) {
        return merged(current, newer, Set.of());
    }

    /** The same, leaving out the cookies in {@code dropped} (site, a line break, the cookie's name). */
    public static List<Header> merged(List<Header> current, List<Header> newer, Set<String> dropped) {
        Map<String, Header> byKey = new LinkedHashMap<>();
        for (Header h : newer) byKey.put(h.key(), h);
        List<Header> out = new ArrayList<>();
        boolean changed = false;
        for (Header h : current) {
            Header n = byKey.get(h.key());
            if (n == null) { out.add(h); continue; }
            String value = n.value();
            if (h.name().equalsIgnoreCase("cookie")) {
                Map<String, String> jar = parseCookies(h.value());
                for (Map.Entry<String, String> ck : parseCookies(n.value()).entrySet())
                    if (!dropped.contains(h.site() + "\n" + ck.getKey())) jar.put(ck.getKey(), ck.getValue());
                value = cookieHeader(jar);
            }
            if (!value.equals(h.value())) changed = true;
            out.add(new Header(h.site(), h.name(), value));
        }
        return changed ? out : null;
    }

    public static Map<String, String> parseCookies(String header) {
        Map<String, String> out = new LinkedHashMap<>();
        for (String part : header.split(";")) {
            String p = part.trim();
            if (p.isEmpty()) continue;
            int eq = p.indexOf('=');
            if (eq < 0) out.put(p, ""); else out.put(p.substring(0, eq).trim(), p.substring(eq + 1).trim());
        }
        return out;
    }

    public static String cookieHeader(Map<String, String> jar) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> c : jar.entrySet()) {
            if (sb.length() > 0) sb.append("; ");
            sb.append(c.getKey()).append('=').append(c.getValue());
        }
        return sb.toString();
    }

    // ------------------------------------------------------ the session check

    /**
     * A request from the browser's history fit to be the session check: the
     * newest page or API answer that was fetched with the session and came
     * back 200. Whether it really tells logged in from logged out is for
     * {@link #distinguishes} to say.
     */
    public static List<Check> candidates(List<LogEntry> history, Collection<String> sites, int limit) {
        List<Check> out = new ArrayList<>();
        Set<String> seen = new java.util.HashSet<>();
        int looked = 0;
        for (int i = history.size() - 1; i >= 0 && looked < LOOK_BACK && out.size() < limit; i--) {
            LogEntry e = history.get(i);
            if (!"proxy".equals(e.tool()) || e.service() == null || !sites.contains(e.service().url())) continue;
            looked++;
            try {
                if (e.status() != 200 || !"GET".equals(e.method())) continue;
                String ext = e.fileExtension();
                if (ext != null && ext.matches("(?i)js|css|png|jpe?g|gif|svg|ico|woff2?|ttf|map|webp|mp4")) continue;
                HttpMessage req = e.request();
                if (req == null) continue;
                boolean carries = false;
                for (String line : req.headerLines()) {
                    int c = line.indexOf(':');
                    if (c > 0 && isAuthHeader(line.substring(0, c).trim())) { carries = true; break; }
                }
                if (!carries || !seen.add(e.service().url() + req.requestTarget())) continue;
                Check ch = new Check(e.service(), req.copy(), 200);
                ch.length = e.responseBodyBytes();
                out.add(ch);
            } catch (RuntimeException ignored) { /* an entry that cannot be read is no candidate */ }
        }
        return out;
    }

    /** The same, from the requests a browser made while the engine logged in with it, newest first. */
    static List<Check> candidatesFrom(List<EngineLogin.Seen> seen, int limit) {
        List<Check> out = new ArrayList<>();
        Set<String> had = new java.util.HashSet<>();
        for (int i = seen.size() - 1; i >= 0 && out.size() < limit; i--) {
            EngineLogin.Seen s = seen.get(i);
            HttpMessage req = s.request();
            if (s.status() != 200 || !"GET".equals(req.method())) continue;
            if (req.path().matches("(?i).*\\.(js|css|png|jpe?g|gif|svg|ico|woff2?|ttf|map|webp|mp4)")) continue;
            boolean carries = false;
            for (String line : req.headerLines()) {
                int c = line.indexOf(':');
                if (c > 0 && isAuthHeader(line.substring(0, c).trim())) { carries = true; break; }
            }
            if (!carries || !had.add(s.service().url() + req.requestTarget())) continue;
            out.add(new Check(s.service(), req.copy(), 200));
        }
        return out;
    }

    /** The check's request as the scanner would send it: with the session's headers put on. */
    static HttpMessage dressed(Check c, List<Header> headers, boolean withSession) {
        HttpMessage req = c.request.copy();
        String site = c.service.url();
        // The request came from the browser with its own session on it; take that off first.
        for (String line : new ArrayList<>(req.headerLines())) {
            int i = line.indexOf(':');
            if (i > 0 && isAuthHeader(line.substring(0, i).trim())) req.removeHeader(line.substring(0, i).trim());
        }
        req.removeHeader("If-None-Match");
        req.removeHeader("If-Modified-Since");
        if (withSession)
            for (Header h : headers)
                if (h.site().isEmpty() || h.site().equals(site)) req.setHeader(h.name(), h.value());
        return req;
    }

    /** Send the check with the given headers and say whether the answer is a logged-in one. */
    public static Verdict run(Check c, List<Header> headers) {
        return send(c, headers, true);
    }

    private static Verdict send(Check c, List<Header> headers, boolean withSession) {
        HttpClient.Options opt = new HttpClient.Options();
        opt.followRedirects = false;
        opt.updateContentLength = true;
        HttpClient.Result r = new HttpClient().send(c.service, dressed(c, headers, withSession), opt);
        if (!r.ok()) return new Verdict(State.UNKNOWN, 0, 0, "", "returned no response: " + r.error);
        String location = r.response.header("Location");
        return judge(c, r.response.statusCode(), r.response.body().length, location == null ? "" : location,
                r.response.bodyText());
    }

    /**
     * What an answer says about the session. It is logged out when it holds
     * the logged-out text or looks like the answer the check gave without the
     * session; logged in when it holds the logged-in text or looks like the
     * answer it gave with it; and unknown otherwise. A target that is failing
     * (an error of its own, or too many requests) is always unknown, never a
     * lost session.
     */
    static Verdict judge(Check c, int status, int len, String location, String body) {
        String why = "returned " + status;
        if (status >= 500 || status == 429 || status == 408)
            return new Verdict(State.UNKNOWN, status, len, location, why + ", which indicates a target-side failure");
        if (!c.outText.isEmpty() && ((body != null && body.contains(c.outText)) || location.contains(c.outText)))
            return new Verdict(State.OUT, status, len, location, why + " containing \"" + c.outText + "\"");
        if (!c.text.isEmpty()) {
            if (body != null && body.contains(c.text)) return new Verdict(State.IN, status, len, location, why);
            return new Verdict(State.OUT, status, len, location, why + " without \"" + c.text + "\"");
        }
        boolean sameStatusBothWays = c.outStatus == c.status;
        if (c.outStatus >= 0 && status == c.outStatus
                && (!sameStatusBothWays || near(len, c.outLength))
                && (c.outLocation.isEmpty() || c.outLocation.equals(location)))
            return new Verdict(State.OUT, status, len, location, why
                    + (location.isEmpty() ? "" : " with a redirect to " + location) + ", the same as without a session");
        if (status == c.status && (c.length < 0 || near(len, c.length)))
            return new Verdict(State.IN, status, len, location, why);
        return new Verdict(State.UNKNOWN, status, len, location, why + ", which matches neither the logged-in nor the logged-out response");
    }

    /** Lengths within a fifth of each other (or 200 bytes) are the same page. */
    static boolean near(int a, int b) {
        return Math.abs(a - b) <= Math.max(200, Math.max(a, b) / 5);
    }

    /**
     * Whether the check tells a session from none: it is sent once with the
     * headers and once without, and the two answers must differ. On success
     * the check is tuned to what the logged-in answer looked like; the
     * returned text says what was seen either way.
     */
    public static String distinguishes(Check c, List<Header> headers) {
        // Sent bare, so that neither answer is judged by what an earlier try left behind.
        Check bare = new Check(c.service, c.request, c.status);
        Verdict with = send(bare, headers, true);
        if (with.status() == 0) return "Failed: it " + with.detail();
        if (with.status() != c.status) return "Failed: with the session it returned " + with.status() + ", not " + c.status;
        HttpClient.Options opt = new HttpClient.Options();
        opt.followRedirects = false;
        opt.updateContentLength = true;
        HttpClient.Result out = new HttpClient().send(c.service, dressed(c, headers, false), opt);
        HttpClient.Result in = c.text.isEmpty() && c.outText.isEmpty() ? null : new HttpClient().send(c.service, dressed(c, headers, true), opt);
        if (in != null && in.ok()) {
            String body = in.response.bodyText();
            if (!c.text.isEmpty() && !body.contains(c.text)) return "Failed: with the session the response does not contain \"" + c.text + "\"";
            if (!c.outText.isEmpty() && body.contains(c.outText)) return "Failed: with the session the response contains \"" + c.outText + "\" too";
        }
        if (!out.ok()) {
            c.outStatus = -1; c.outLength = -1; c.outLocation = ""; c.length = -1;
            return "Failed: without the session it returned no response, so the two cannot be compared";
        }
        int outStatus = out.response.statusCode(), outLen = out.response.body().length;
        String outLocation = out.response.header("Location");
        String outBody = out.response.bodyText();
        if (!c.text.isEmpty() && outBody.contains(c.text)) return "Failed: \"" + c.text + "\" is also present without the session";
        c.outStatus = outStatus; c.outLength = outLen; c.outLocation = outLocation == null ? "" : outLocation;
        if (outStatus != with.status()) {
            c.length = -1;
            return "Good: this application returned " + with.status() + " with the session and " + outStatus + " without it";
        }
        if (!c.text.isEmpty()) return "Good: \"" + c.text + "\" is present only with the session";
        if (!c.outText.isEmpty() && outBody.contains(c.outText)) return "Good: \"" + c.outText + "\" is present only without the session";
        if (!near(with.length(), outLen)) {
            c.length = with.length();
            return "Good: this application returned " + with.length() + " bytes with the session and " + outLen + " without it";
        }
        c.outStatus = -1; c.outLength = -1; c.outLocation = "";
        return "Failed: this application responds identically with and without the session, so the check cannot detect session loss";
    }

    /**
     * Try a check on the application: send it with and without the session,
     * record what came back, and find which of the session's headers it
     * depends on by sending it with each one left out in turn. Nothing about
     * the application is assumed; a check is usable only when the two answers
     * were seen to differ.
     */
    public static void measure(Check c, List<Header> session, List<Header> extra) {
        List<Header> all = new ArrayList<>(extra);
        all.addAll(session);
        String said = distinguishes(c, all);
        c.usable = said.startsWith("Good");
        c.measured = said.substring(said.indexOf(':') + 1).trim();
        c.needs.clear();
        if (!c.usable) return;
        List<Header> own = new ArrayList<>();
        for (Header h : session) if (h.site().isEmpty() || h.site().equals(c.service.url())) own.add(h);
        if (own.size() == 1) { c.needs.add(own.get(0).key()); return; }
        for (Header h : own) {
            List<Header> rest = new ArrayList<>(all);
            rest.remove(h);
            if (run(c, rest).state() != State.IN) c.needs.add(h.key());
        }
    }

    /** A copy of a check carrying the proof texts given for the scan. */
    public static Check withProof(Check from, String inProof, String outProof) {
        Check c = new Check(from.service, from.request, from.status);
        c.text = !from.text.isEmpty() ? from.text : inProof == null ? "" : inProof.trim();
        c.outText = outProof == null ? "" : outProof.trim();
        c.length = from.length;
        return c;
    }

    /**
     * From requests the session was seen to work on, the checks to use: each
     * is tried on the application, and one is kept for every session header
     * that some request was found to depend on, so that each host and each
     * cookie or token is watched by a request of its own where there is one.
     * With {@code each} off, the first usable one is taken alone.
     */
    public static List<Check> choose(List<Check> candidates, List<Header> session, List<Header> extra,
                                     boolean each, String inProof, String outProof) {
        List<Check> out = new ArrayList<>();
        Set<String> covered = new java.util.LinkedHashSet<>();
        for (Check candidate : candidates) {
            if (each && !out.isEmpty()) {
                // Nothing left to learn from a host whose headers are all watched already.
                boolean more = false;
                for (Header h : session)
                    if ((h.site().isEmpty() || h.site().equals(candidate.service.url())) && !covered.contains(h.key())) more = true;
                if (!more) continue;
            }
            Check c = withProof(candidate, inProof, outProof);
            measure(c, session, extra);
            if (!c.usable) continue;
            if (!each) { out.add(c); break; }
            if (out.isEmpty() || !covered.containsAll(c.needs)) { out.add(c); covered.addAll(c.needs); }
            if (covered.size() >= session.size()) break;
        }
        return out;
    }

    /** The session headers that none of the checks depends on: their ending would not be noticed. */
    public static List<Header> unwatched(List<Check> checks, List<Header> session) {
        Set<String> covered = new java.util.HashSet<>();
        for (Check c : checks) if (c.usable) covered.addAll(c.needs);
        List<Header> out = new ArrayList<>();
        for (Header h : session) if (!covered.contains(h.key())) out.add(h);
        return out;
    }

    /**
     * Candidates from every one of the sites, a few from each and taken in
     * turn, so that an application spread over many hosts has each of them
     * looked at and not only the one browsed last.
     */
    public static List<Check> candidatesAcross(List<LogEntry> history, Collection<String> sites, int perSite) {
        List<List<Check>> bySite = new ArrayList<>();
        for (String site : sites) bySite.add(candidates(history, Set.of(site), perSite));
        List<Check> out = new ArrayList<>();
        for (int i = 0; i < perSite; i++)
            for (List<Check> l : bySite) if (i < l.size()) out.add(l.get(i));
        return out;
    }

    /**
     * Text found in one answer and not in the other, to offer as proof: words
     * and short phrases of the logged-in answer that the logged-out one lacks.
     */
    public static List<String> proofs(String has, String lacks, int limit) {
        List<String> out = new ArrayList<>();
        if (has == null || lacks == null) return out;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N} .@_'-]{3,38}[\\p{L}\\p{N}]")
                .matcher(has.replaceAll("(?is)<script.*?</script>|<style.*?</style>", " ").replaceAll("<[^>]*>", "\n"));
        while (m.find() && out.size() < limit) {
            String t = m.group().trim();
            if (!lacks.contains(t) && !out.contains(t)) out.add(t);
        }
        return out;
    }

    /** Send the check both ways and return the two bodies: logged in first, logged out second; null when either fails. */
    public static String[] bothAnswers(Check c, List<Header> headers) {
        HttpClient.Options opt = new HttpClient.Options();
        opt.followRedirects = false;
        opt.updateContentLength = true;
        HttpClient.Result in = new HttpClient().send(c.service, dressed(c, headers, true), opt);
        HttpClient.Result out = new HttpClient().send(c.service, dressed(c, headers, false), opt);
        if (!in.ok() || !out.ok()) return null;
        String loc = out.response.header("Location");
        return new String[] { in.response.bodyText(), out.response.bodyText() + (loc == null ? "" : "\n" + loc) };
    }
}
