package opensuite.proxy;

import opensuite.testkit.Expect;
import opensuite.testkit.Harness;

/** The page at http://opensuite/: the built-in browser's start page and the place the CA certificate is fetched from. */
public final class StartPageTest {
    public void run() {
        Harness.suite("start page");

        Harness.test("it names the proxy port and offers the certificate", () -> {
            String html = StartPage.html(8085, "-----BEGIN CERTIFICATE-----\nAB<C\n-----END CERTIFICATE-----");
            Expect.isTrue(html.contains("127.0.0.1:8085"), "the port the proxy listens on");
            Expect.isTrue(html.contains("href=\"/cert/download\""), "the certificate link other browsers use");
            Expect.isTrue(html.contains("AB&lt;C"), "the certificate text is escaped");
        });

        Harness.test("it loads nothing from anywhere else", () -> {
            String html = StartPage.html(8080, "x");
            Expect.isTrue(!html.contains("src=\"http") && !html.contains("href=\"http") && !html.contains("url(http"),
                    "no outside image, script, style or link: opening it adds nothing to the proxy history");
        });
    }
}
