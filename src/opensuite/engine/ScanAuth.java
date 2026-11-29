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

    /** A request that answers one way when logged in and another when not. */
    public static final class Check {
        public HttpService service;
        public HttpMessage request;
        /** The status a logged-in answer has. */
        public int status = 200;
        /** Text a logged-in answer contains, or empty when the status is enough. */
        public String text = "";
        /** The length a logged-in answer has, or -1 when the status is enough. */
        public int length = -1;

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

    /** What a check found. */
    public record Verdict(boolean loggedIn, int status, int length, String detail) {}

    public Mode mode = Mode.NONE;
    /** The session's headers: ticked in the wizard, or returned by a login. */
    public final List<Header> headers = new ArrayList<>();
    /** Headers typed in by hand, sent as well whatever the mode. */
    public final List<Header> extra = new ArrayList<>();
    /** Take up a newer session when the browser gets one while the scan runs. */
    public boolean follow = true;
    /** The session check, or null to have one worked out when the scan starts. */
    public Check check;
    /** Leave links that log out alone. */
    public boolean skipLogout = true;
    public String username = "", password = "";
    /** How to log in with the credentials, or null to find out when the scan starts. */
    public LoginFlow.Template login;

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
        a.check = check; a.skipLogout = skipLogout; a.username = username; a.password = password; a.login = login;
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
            for (String line : req.headerLines()) {
                int c = line.indexOf(':');
                if (c <= 0) continue;
                String name = line.substring(0, c).trim(), value = line.substring(c + 1).trim();
                if (value.isEmpty() || !isAuthHeader(name)) continue;
                if (name.equalsIgnoreCase("cookie")) {
                    // Going back in time: a cookie already seen has its newest value.
                    Map<String, String> jar = cookies.computeIfAbsent(site, k -> new LinkedHashMap<>());
                    for (Map.Entry<String, String> ck : parseCookies(value).entrySet()) jar.putIfAbsent(ck.getKey(), ck.getValue());
                } else {
                    Header h = new Header(site, name, value);
                    found.putIfAbsent(h.key(), h);
                }
            }
        }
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
                jar.putAll(parseCookies(n.value()));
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
        if (!r.ok()) return new Verdict(false, 0, 0, "no answer: " + r.error);
        int status = r.response.statusCode();
        int len = r.response.body().length;
        boolean ok = status == c.status;
        String why = "answered " + status;
        if (ok && !c.text.isEmpty() && !r.response.bodyText().contains(c.text)) {
            ok = false; why += " without \"" + c.text + "\"";
        }
        if (ok && c.length >= 0 && !near(len, c.length)) {
            ok = false; why += " with " + len + " bytes where a logged-in answer has about " + c.length;
        }
        return new Verdict(ok, status, len, why);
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
        int wantLength = c.length;
        c.length = -1;
        Verdict with = send(c, headers, true);
        if (with.status() == 0) { c.length = wantLength; return "Failed: " + with.detail(); }
        Verdict without = send(c, headers, false);
        if (with.status() != c.status) {
            c.length = wantLength;
            return "Failed: with the session it answered " + with.status() + ", not " + c.status;
        }
        if (!c.text.isEmpty() && !with.loggedIn()) { c.length = wantLength; return "Failed: " + with.detail(); }
        if (without.status() != with.status()) {
            return "Good: " + with.status() + " with the session, " + (without.status() == 0 ? "no answer" : without.status()) + " without";
        }
        if (!c.text.isEmpty()) {
            // The text is the test: without the session it must be missing.
            HttpClient.Options opt = new HttpClient.Options();
            opt.updateContentLength = true;
            HttpClient.Result r = new HttpClient().send(c.service, dressed(c, headers, false), opt);
            if (r.ok() && !r.response.bodyText().contains(c.text)) return "Good: the text is there only with the session";
            return "Failed: the text is there without the session too";
        }
        if (!near(with.length(), without.length())) {
            c.length = with.length();
            return "Good: " + with.length() + " bytes with the session, " + without.length() + " without";
        }
        c.length = wantLength;
        return "Failed: the answer is the same with and without the session, so it cannot tell when the session ends";
    }
}
