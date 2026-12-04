package opensuite.ui;

import opensuite.core.*;
import opensuite.testkit.Expect;
import opensuite.testkit.Harness;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Base64;

/**
 * The Burp import: sniffs what a chosen file is, reads Burp's "Export Items"
 * XML, and lands every request and response in the shared history.
 */
public final class BurpImportTest {

    private static final String EXPORT = """
            <?xml version="1.0"?>
            <items burpVersion="2026.2.1">
              <item>
                <url><![CDATA[https://example.com:8443/login]]></url>
                <host ip="203.0.113.7"><![CDATA[example.com]]></host>
                <port>8443</port>
                <protocol>https</protocol>
                <method><![CDATA[POST]]></method>
                <path><![CDATA[/login]]></path>
                <extension><![CDATA[php]]></extension>
                <request base64="true"><![CDATA[%s]]></request>
                <status><![CDATA[302]]></status>
                <responselength><![CDATA[512]]></responselength>
                <mimetype><![CDATA[HTML]]></mimetype>
                <response base64="true"><![CDATA[%s]]></response>
                <comment><![CDATA[check the redirect]]></comment>
              </item>
              <item>
                <url><![CDATA[http://example.org/robots.txt]]></url>
                <host><![CDATA[example.org]]></host>
                <port></port>
                <protocol>http</protocol>
                <method><![CDATA[GET]]></method>
                <path><![CDATA[/robots.txt]]></path>
                <request base64="false">GET /robots.txt HTTP/1.1&#13;
            Host: example.org&#13;
            &#13;</request>
                <status></status>
                <response base64="true"></response>
              </item>
            </items>
            """;

    /** A case body that may throw: the harness takes a plain Runnable. */
    private interface Body { void run() throws Exception; }

    private static void t(String name, Body body) {
        Harness.test(name, () -> {
            try {
                body.run();
            } catch (AssertionError e) {
                throw e;
            } catch (Exception e) {
                throw new AssertionError(name + ": " + e, e);
            }
        });
    }

    private static String b64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    private static File file(byte[] bytes) throws Exception {
        File f = Files.createTempFile("opensuite-burp", ".bin").toFile();
        Files.write(f.toPath(), bytes);
        f.deleteOnExit();
        return f;
    }

    private static File exportXml() throws Exception {
        return file((EXPORT
                .replaceFirst("%s", b64("POST /login HTTP/1.1\r\nHost: example.com\r\n\r\nuser=1"))
                .replaceFirst("%s", b64("HTTP/1.1 302 Found\r\nLocation: /ok\r\n\r\nok")))
                .getBytes(StandardCharsets.UTF_8));
    }

    public void run() {
        Harness.suite("Burp import");

        t("sniffing tells a Burp export, a project file and a Burp project apart", () -> {
            Expect.equal(BurpImport.sniff(exportXml()), BurpImport.Kind.BURP_XML, "the export is XML");
            Expect.equal(BurpImport.sniff(file(new byte[] {'P', 'K', 3, 4, 1, 2, 3, 4})),
                    BurpImport.Kind.SUITE_PROJECT, "a zip is an Open Suite project");
            byte[] sqlite = "SQLite format 3\0rest of a burp project".getBytes(StandardCharsets.UTF_8);
            Expect.equal(BurpImport.sniff(file(sqlite)), BurpImport.Kind.BURP_PROJECT,
                    "a SQLite file is a Burp project");
            Expect.equal(BurpImport.sniff(file(new byte[] {(byte) 0xAC, (byte) 0xED, 0, 5})),
                    BurpImport.Kind.BURP_PROJECT, "java serialisation is a Burp project too");
            Expect.equal(BurpImport.sniff(file(
                    new byte[] {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17})),
                    BurpImport.Kind.UNKNOWN, "unknown bytes are unknown");
        });

        t("an export lands every item in the shared history", () -> {
            File f = exportXml();
            SuiteContext ctx = new SuiteContext();
            int n = BurpImport.importAll(ctx, f);
            Expect.equal(n, 2, "both items are imported");
            var all = ctx.store().all();
            Expect.equal(all.size(), 2, "the history holds both");

            LogEntry first = all.get(0);
            Expect.equal(first.service().host(), "example.com", "host");
            Expect.equal(first.service().port(), 8443, "port");
            Expect.isTrue(first.service().secure(), "https is secure");
            Expect.isTrue(new String(first.request().raw(), StandardCharsets.UTF_8)
                    .startsWith("POST /login HTTP/1.1\r\n"), "the request bytes came across");
            Expect.equal(first.response().statusCode(), 302, "the response status came across");
            Expect.equal(first.notes(), "check the redirect", "the comment became a note");

            LogEntry second = all.get(1);
            Expect.equal(second.service().host(), "example.org", "second host");
            Expect.equal(second.service().port(), 80, "an empty port falls back per protocol");
            Expect.isFalse(second.service().secure(), "http is not secure");
            Expect.isTrue(new String(second.request().raw(), StandardCharsets.UTF_8)
                    .contains("GET /robots.txt"), "a plain (non-base64) request is read as text");
            Expect.isTrue(new String(second.request().raw(), StandardCharsets.UTF_8)
                    .contains("\r\n"), "xml entities decode to the real line ends");
            Expect.isNull(second.response(), "an empty response element makes no response");
        });

        t("an xml file with no items imports nothing", () -> {
            SuiteContext ctx = new SuiteContext();
            int n = BurpImport.importAll(ctx, file(
                    "<items burpVersion=\"2026.2.1\"></items>".getBytes(StandardCharsets.UTF_8)));
            Expect.equal(n, 0, "nothing to import");
            Expect.equal(ctx.store().all().size(), 0, "the history stays empty");
        });
    }
}
