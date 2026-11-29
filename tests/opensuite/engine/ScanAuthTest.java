package opensuite.engine;

import opensuite.core.Bytes;
import opensuite.core.HttpMessage;
import opensuite.core.HttpService;
import opensuite.core.LogEntry;
import opensuite.testkit.Expect;
import opensuite.testkit.Harness;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tests how a scan's session is picked out of the proxy history and kept up
 * to date, how a login form is read and filled in, and the patterns handed
 * to the engine. Nothing here touches the network.
 */
public final class ScanAuthTest {

    private static LogEntry entry(String tool, HttpService svc, String raw) {
        return new LogEntry(tool, svc, new HttpMessage(Bytes.bytes(raw)));
    }

    private static ScanAuth.Header find(List<ScanAuth.Header> hs, String site, String name) {
        for (ScanAuth.Header h : hs) if (h.site().equals(site) && h.name().equalsIgnoreCase(name)) return h;
        return null;
    }

    public void run() {
        Harness.suite("Scan session");

        HttpService app = HttpService.of("app.test", 443, true), api = HttpService.of("api.test", 443, true),
                other = HttpService.of("elsewhere.test", 443, true);

        Harness.test("session headers are told from ordinary ones", () -> {
            for (String n : List.of("Cookie", "Authorization", "X-Api-Key", "X-Auth-Token", "X-CSRF-Token", "X-XSRF-TOKEN", "apikey"))
                Expect.isTrue(ScanAuth.isAuthHeader(n), n);
            for (String n : List.of("Accept", "User-Agent", "Proxy-Authorization", "Sec-Fetch-Site", "Content-Type", "Referer", "Host"))
                Expect.isFalse(ScanAuth.isAuthHeader(n), n);
        });

        Harness.test("the newest session of each site is taken from the proxy history", () -> {
            List<LogEntry> h = new ArrayList<>();
            h.add(entry("proxy", app, "GET / HTTP/1.1\r\nHost: app.test\r\nCookie: session=old; theme=dark\r\n\r\n"));
            h.add(entry("proxy", api, "GET /me HTTP/1.1\r\nHost: api.test\r\nAuthorization: Bearer one\r\n\r\n"));
            h.add(entry("proxy", other, "GET / HTTP/1.1\r\nHost: elsewhere.test\r\nCookie: x=1\r\n\r\n"));
            h.add(entry("repeater", app, "GET / HTTP/1.1\r\nHost: app.test\r\nCookie: session=fromrepeater\r\n\r\n"));
            h.add(entry("proxy", app, "GET /cart HTTP/1.1\r\nHost: app.test\r\nCookie: session=new\r\nAccept: */*\r\n\r\n"));
            h.add(entry("proxy", api, "GET /me HTTP/1.1\r\nHost: api.test\r\nAuthorization: Bearer two\r\nX-Api-Key: k1\r\n\r\n"));
            List<ScanAuth.Header> got = ScanAuth.capture(h, Set.of(app.url(), api.url()), 0);
            Expect.equal(find(got, app.url(), "Cookie").value(), "session=new; theme=dark", "cookies merged, newest value first");
            Expect.equal(find(got, api.url(), "Authorization").value(), "Bearer two", "newest token");
            Expect.equal(find(got, api.url(), "X-Api-Key").value(), "k1", "other session headers come too");
            Expect.isNull(find(got, other.url(), "Cookie"), "a site that is not a target is left out");
            Expect.equal(got.size(), 3, "nothing else");
        });

        Harness.test("only entries after the mark are read when following the browser", () -> {
            List<LogEntry> h = new ArrayList<>();
            LogEntry first = entry("proxy", app, "GET / HTTP/1.1\r\nHost: app.test\r\nCookie: session=a\r\n\r\n");
            h.add(first);
            Expect.equal(ScanAuth.capture(h, Set.of(app.url()), first.number()).size(), 0, "nothing new");
            h.add(entry("proxy", app, "GET / HTTP/1.1\r\nHost: app.test\r\nCookie: session=b\r\n\r\n"));
            Expect.equal(ScanAuth.capture(h, Set.of(app.url()), first.number()).get(0).value(), "session=b", "the newer one");
        });

        Harness.test("a newer session replaces the scan's, and only the headers it chose", () -> {
            List<ScanAuth.Header> current = List.of(new ScanAuth.Header("https://app.test", "Cookie", "session=a; csrf=1"),
                    new ScanAuth.Header("https://api.test", "Authorization", "Bearer one"));
            List<ScanAuth.Header> newer = List.of(new ScanAuth.Header("https://app.test", "Cookie", "session=b"),
                    new ScanAuth.Header("https://app.test", "X-Api-Key", "not chosen"));
            List<ScanAuth.Header> m = ScanAuth.merged(current, newer);
            Expect.notNull(m, "changed");
            Expect.equal(m.size(), 2, "no header added");
            Expect.equal(m.get(0).value(), "session=b; csrf=1", "the cookie that changed, with the one that did not");
            Expect.equal(m.get(1).value(), "Bearer one", "untouched");
            Expect.isNull(ScanAuth.merged(m, newer), "the same again changes nothing");
        });

        Harness.test("the check's request loses the browser's session and gains the scan's", () -> {
            ScanAuth.Check c = new ScanAuth.Check(app, new HttpMessage(Bytes.bytes(
                    "GET /account HTTP/1.1\r\nHost: app.test\r\nCookie: session=browser\r\nAuthorization: Bearer browser\r\nIf-None-Match: \"x\"\r\n\r\n")), 200);
            List<ScanAuth.Header> hs = List.of(new ScanAuth.Header("https://app.test", "Cookie", "session=scan"),
                    new ScanAuth.Header("https://api.test", "Authorization", "Bearer api"));
            HttpMessage with = ScanAuth.dressed(c, hs, true), without = ScanAuth.dressed(c, hs, false);
            Expect.equal(with.header("Cookie"), "session=scan", "the scan's cookie");
            Expect.isNull(with.header("Authorization"), "another site's token is not sent here");
            Expect.isNull(with.header("If-None-Match"), "no cached answer");
            Expect.isNull(without.header("Cookie"), "bare without the session");
        });

        Harness.test("page lengths are compared loosely", () -> {
            Expect.isTrue(ScanAuth.near(5000, 5600), "within a fifth");
            Expect.isTrue(ScanAuth.near(100, 250), "small pages within 200 bytes");
            Expect.isFalse(ScanAuth.near(5000, 900), "a different page");
        });

        Harness.test("a login form is read into a request with the credentials marked", () -> {
            String html = "<html><form action=\"/search\"><input name=q></form>"
                    + "<form method=\"post\" action=\"/session?next=%2Faccount\">"
                    + "<input type=\"hidden\" name=\"csrf\" value=\"abc&amp;1\">"
                    + "<input type=\"email\" name=\"email\"><input type='password' name='pw'>"
                    + "<input type=checkbox name=remember value=1 checked><input type=checkbox name=news value=1>"
                    + "<button type=\"submit\" name=\"go\" value=\"Sign in\">Sign in</button></form></html>";
            LoginFlow.Template t = LoginFlow.formIn(app, "/login", html);
            Expect.notNull(t, "found the form with the password field");
            Expect.equal(t.request.method(), "POST", "method");
            Expect.equal(t.request.requestTarget(), "/session?next=%2Faccount", "action");
            Expect.equal(t.request.bodyText(), "csrf=abc%261&email=" + LoginFlow.USER + "&pw=" + LoginFlow.PASS + "&remember=1&go=Sign+in", "body");
            Expect.equal(t.request.header("Content-Length"), String.valueOf(t.request.body().length), "length set");
            Expect.equal(t.pagePath, "/login", "the page to fetch first");
            Expect.isNull(LoginFlow.formIn(app, "/", "<form><input name=q></form>"), "no password field, no login");
            Expect.isNull(LoginFlow.formIn(app, "/", "<form action='https://sso.other/login'><input type=password name=p></form>"), "a form posting elsewhere");
        });

        Harness.test("a login seen in the proxy history becomes the template", () -> {
            List<LogEntry> h = new ArrayList<>();
            h.add(entry("proxy", app, "POST /login HTTP/1.1\r\nHost: app.test\r\nCookie: pre=1\r\nReferer: https://app.test/signin?x=1\r\n"
                    + "Content-Type: application/x-www-form-urlencoded\r\nContent-Length: 44\r\n\r\ncsrf=old&user=alice%40x.test&pass=s3cr%26t%21"));
            LoginFlow.Template t = LoginFlow.fromHistory(h, Set.of(app.url()), "alice@x.test", "s3cr&t!");
            Expect.notNull(t, "found");
            Expect.equal(t.request.bodyText(), "csrf=old&user=" + LoginFlow.USER + "&pass=" + LoginFlow.PASS, "credentials marked");
            Expect.isNull(t.request.header("Cookie"), "the old cookie is dropped");
            Expect.equal(t.pagePath, "/signin?x=1", "the form's page from the referer");
            Expect.isNull(LoginFlow.fromHistory(h, Set.of(app.url()), "alice@x.test", "wrong"), "another password is not in it");

            List<LogEntry> j = new ArrayList<>();
            j.add(entry("proxy", api, "POST /auth HTTP/1.1\r\nHost: api.test\r\nContent-Type: application/json\r\nContent-Length: 40\r\n\r\n"
                    + "{\"username\":\"bob\",\"password\":\"p\\\"w\"}"));
            LoginFlow.Template tj = LoginFlow.fromHistory(j, Set.of(api.url()), "bob", "p\"w");
            Expect.notNull(tj, "a JSON login");
            Expect.isTrue(tj.json, "known to be JSON");
            Expect.equal(tj.request.bodyText(), "{\"username\":\"" + LoginFlow.USER + "\",\"password\":\"" + LoginFlow.PASS + "\"}", "marked");
        });

        Harness.test("fresh hidden fields replace the ones in a remembered login", () -> {
            Map<String, String> hidden = new LinkedHashMap<>();
            hidden.put("csrf", "new value");
            Expect.equal(LoginFlow.refresh("csrf=old&user=U&pass=P&keep=1", hidden), "csrf=new+value&user=U&pass=P&keep=1", "only the hidden field");
        });

        Harness.test("cookies and tokens are taken from a login's answers", () -> {
            Map<String, String> jar = new LinkedHashMap<>();
            jar.put("pre", "1");
            LoginFlow.learn(new HttpMessage(Bytes.bytes("HTTP/1.1 302 Found\r\nSet-Cookie: session=abc; Path=/; HttpOnly\r\n"
                    + "Set-Cookie: pre=; Max-Age=0\r\nSet-Cookie: lang=en\r\n\r\n")), jar);
            Expect.equal(ScanAuth.cookieHeader(jar), "session=abc; lang=en", "set, and the cleared one dropped");
            Expect.equal(LoginFlow.token("{\"user\":\"a\",\"access_token\":\"eyJhbGciOi.eyJzdWIi.sig-_123\"}"), "eyJhbGciOi.eyJzdWIi.sig-_123", "token");
            Expect.isNull(LoginFlow.token("{\"token\":\"short\"}"), "too short to be one");
            Expect.isNull(LoginFlow.token("<html>token</html>"), "a page is not a token");
            Expect.isTrue(LoginFlow.asksForPassword("<form><input name=u><INPUT TYPE='password' name=p></form>"), "a login form");
            Expect.isFalse(LoginFlow.asksForPassword("<p>Your password was changed</p><input type=text name=q>"), "a page that only mentions one");
        });

        Harness.test("links are kept to the site", () -> {
            Expect.equal(LoginFlow.resolve(app, "/a/b", "c?x=1"), "/a/c?x=1", "relative");
            Expect.equal(LoginFlow.resolve(app, "/a/b", "https://app.test/z"), "/z", "absolute to the same site");
            Expect.isNull(LoginFlow.resolve(app, "/a/b", "https://other.test/z"), "another site");
            Expect.isNull(LoginFlow.resolve(app, "/a/b", "http://app.test/z"), "another scheme is another service");
        });

        Harness.test("an unpacked engine is replaced when its add-ons differ", () -> {
            Expect.equal(ZapEngine.marker("2.17.0", "abc123"), "2.17.0 abc123", "version and contents");
            Expect.isFalse("2.17.0".equals(ZapEngine.marker("2.17.0", "abc123")), "an older unpacking marked by version alone no longer matches");
            Expect.equal(ZapEngine.marker("2.17.0", null), "2.17.0", "a build without a fingerprint");
            Expect.isNull(ZapEngine.marker(null, "abc"), "no bundled engine");
            try {
                java.nio.file.Path d = java.nio.file.Files.createTempDirectory("engine-test");
                java.nio.file.Files.createDirectories(d.resolve("plugin"));
                java.nio.file.Files.createDirectories(d.resolve("db"));
                java.nio.file.Files.writeString(d.resolve("zap-2.16.0.jar"), "old");
                java.nio.file.Files.writeString(d.resolve("plugin/spider-release-0.1.zap"), "old");
                java.nio.file.Files.writeString(d.resolve("db/keep.txt"), "kept");
                java.nio.file.Files.writeString(d.resolve("README"), "kept");
                ZapEngine.clearOld(d);
                Expect.isFalse(java.nio.file.Files.exists(d.resolve("zap-2.16.0.jar")), "the old engine jar goes");
                Expect.isFalse(java.nio.file.Files.exists(d.resolve("plugin/spider-release-0.1.zap")), "old add-ons go");
                Expect.isTrue(java.nio.file.Files.exists(d.resolve("db/keep.txt")), "other folders stay");
                Expect.isTrue(java.nio.file.Files.exists(d.resolve("README")), "other files stay");
            } catch (java.io.IOException e) {
                throw new RuntimeException(e);
            }
        });

        Harness.test("patterns handed to the engine match what they should", () -> {
            String site = SessionGuard.regex("https://app.test:8443");
            Expect.isTrue("https://app.test:8443/a?b=1".matches(site + "(/.*)?"), "a page of the site");
            Expect.isTrue("https://app.test:8443".matches(site + "(/.*)?"), "the bare site");
            Expect.isFalse("https://appxtest:8443/a".matches(site + "(/.*)?"), "the dot is a dot");
            Expect.isFalse("https://app.test:84430/a".matches(site + "(/.*)?"), "another port");
            String out = "(?i)" + site + "/[^?#]*(log[-_]?out|sign[-_]?out|log[-_]?off|sign[-_]?off)[^?#]*(\\?.*)?";
            Expect.isTrue("https://app.test:8443/account/Logout".matches(out), "logout");
            Expect.isTrue("https://app.test:8443/sign_out?next=/".matches(out), "sign_out with a query");
            Expect.isFalse("https://app.test:8443/page?next=/logout".matches(out), "only in the path");
            Expect.isFalse("https://app.test:8443/blog/outline".matches(out), "not a log out");
        });
    }
}
