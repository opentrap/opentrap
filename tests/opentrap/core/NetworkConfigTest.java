package opentrap.core;

import opentrap.testkit.Expect;
import opentrap.testkit.Harness;

import java.net.InetAddress;

/** Settings > Network as the HTTP client applies it. */
public final class NetworkConfigTest {

    public void run() {
        Harness.suite("network settings");

        Harness.test("a hostname override gives the address and keeps the name", () -> {
            String rows = "true\tapp.test\t10.1.2.3\nfalse\toff.test\t10.9.9.9\ntrue\tbad.test\tnot-an-ip.example\n";
            Expect.isTrue("10.1.2.3".equals(NetworkConfig.override(rows, "APP.test")), "matched whatever the case");
            Expect.isTrue(NetworkConfig.override(rows, "off.test") == null, "a disabled row is ignored");
            Expect.isTrue(NetworkConfig.override(rows, "bad.test") == null, "only a literal address is taken");
            Expect.isTrue(NetworkConfig.override(rows, "other.test") == null, "no row, no override");
            Settings s = new Settings();
            try {
                s.set(NetworkConfig.DNS_OVERRIDES, rows);
                NetworkConfig.bind(s);
                InetAddress a = unchecked(() -> NetworkConfig.resolve("app.test"));
                Expect.isTrue("10.1.2.3".equals(a.getHostAddress()) && "app.test".equals(a.getHostName()), a.toString());
            } finally { s.remove(NetworkConfig.DNS_OVERRIDES); NetworkConfig.bind(null); }
        });

        Harness.test("the preferred address family comes first when there is one", () -> {
            InetAddress v4 = unchecked(() -> InetAddress.getByName("192.0.2.1")), v6 = unchecked(() -> InetAddress.getByName("2001:db8::1"));
            InetAddress[] both = { v6, v4 };
            Expect.isTrue(NetworkConfig.prefer(both, "ipv4") == v4, "IPv4 preferred");
            Expect.isTrue(NetworkConfig.prefer(both, "ipv6") == v6, "IPv6 preferred");
            Expect.isTrue(NetworkConfig.prefer(both, "system") == v6, "the system's order otherwise");
            Expect.isTrue(NetworkConfig.prefer(new InetAddress[]{ v6 }, "ipv4") == v6, "none of the family: the first there is");
        });

        Harness.test("the SOCKS proxy is used unless switched off or the host bypasses it", () -> {
            Settings s = new Settings();
            try {
                NetworkConfig.bind(s);
                s.set(NetworkConfig.SOCKS_HOST, "127.0.0.1");
                s.set(NetworkConfig.SOCKS_PORT, "9050");
                Expect.isTrue(NetworkConfig.socksFor("a.test") == null, "off");
                s.setBool(NetworkConfig.SOCKS_ON, true);
                UpstreamProxy p = NetworkConfig.socksFor("a.test");
                Expect.isTrue(p != null && p.type == UpstreamProxy.Type.SOCKS && p.port == 9050, "on");
                s.set(NetworkConfig.SOCKS_BYPASS, "*.internal.test\nlocalhost\n");
                Expect.isTrue(NetworkConfig.socksFor("db.internal.test") == null && NetworkConfig.socksFor("localhost") == null, "bypassed");
                Expect.isTrue(NetworkConfig.socksFor("a.test") != null, "others still go through it");
                Expect.isTrue(NetworkConfig.socksLogin("127.0.0.1") == null, "no login without a username");
                s.set(NetworkConfig.SOCKS_USER, "u");
                s.set(NetworkConfig.SOCKS_PASSWORD, "p");
                Expect.isTrue(NetworkConfig.socksLogin("127.0.0.1") != null && NetworkConfig.socksLogin("elsewhere.test") == null,
                        "the login goes to the configured proxy only");
            } finally {
                for (String k : new String[]{ NetworkConfig.SOCKS_HOST, NetworkConfig.SOCKS_PORT, NetworkConfig.SOCKS_ON, NetworkConfig.SOCKS_BYPASS,
                        NetworkConfig.SOCKS_USER, NetworkConfig.SOCKS_PASSWORD }) s.remove(k);
                NetworkConfig.bind(null);
            }
        });

        Harness.test("custom protocols and ciphers are the chosen ones that the runtime supports", () -> {
            String[] supported = { "SSLv2Hello", "TLSv1.2", "TLSv1.3", "TLS_EMPTY_RENEGOTIATION_INFO_SCSV" };
            String[] all = NetworkConfig.usable(supported, null);
            Expect.isTrue(all.length == 2 && NetworkConfig.has(all, "TLSv1.2") && NetworkConfig.has(all, "TLSv1.3"), "all usable ones");
            String[] one = NetworkConfig.usable(supported, "TLSv1.3, TLSv9");
            Expect.isTrue(one.length == 1 && one[0].equals("TLSv1.3"), "only what is both chosen and supported");
        });

        Harness.test("a client certificate row is picked by host, first match first", () -> {
            String rows = "true\t*.corp.test\tPKCS12\ta\ts\ti\t\tRSA\t/x/one.p12\tpw\n"
                        + "false\t*\tPKCS12\ta\ts\ti\t\tRSA\t/x/off.p12\tpw\n"
                        + "true\t\tPKCS12\ta\ts\ti\t\tRSA\t/x/any.p12\tpw\n";
            Expect.isTrue("/x/one.p12".equals(NetworkConfig.clientRow(rows, "app.corp.test")[8]), "the host's own row");
            Expect.isTrue("/x/any.p12".equals(NetworkConfig.clientRow(rows, "other.test")[8]), "a row with no host serves every host");
            Expect.isTrue(NetworkConfig.clientRow("", "other.test") == null, "no rows");
        });

        Harness.test("verification is off unless asked for, and then uses a checking context", () -> {
            Settings s = new Settings();
            try {
                NetworkConfig.bind(s);
                Expect.isTrue(!NetworkConfig.verifies() && !NetworkConfig.special("a.test"), "off by default, as the reference");
                javax.net.ssl.SSLContext open = unchecked(() -> NetworkConfig.context("a.test"));
                s.setBool(NetworkConfig.TLS_VERIFY, true);
                javax.net.ssl.SSLContext checking = unchecked(() -> NetworkConfig.context("a.test"));
                Expect.isTrue(NetworkConfig.verifies() && NetworkConfig.special("a.test") && checking != open, "a context of its own when verifying");
            } finally { s.remove(NetworkConfig.TLS_VERIFY); NetworkConfig.bind(null); }
        });
    }

    private interface Throwing<T> { T get() throws Exception; }

    private static <T> T unchecked(Throwing<T> t) {
        try { return t.get(); } catch (Exception e) { throw new IllegalStateException(e); }
    }
}
