package opentrap.ui.settings;

import opentrap.core.Settings;
import opentrap.core.SuiteContext;
import opentrap.ui.OptionsPage;
import opentrap.ui.Ui;

import javax.swing.*;

/** Settings > Network pages: Connections, DNS, TLS, HTTP. */
public final class NetworkPages {
    private NetworkPages() {}

    public static SettingsPage connections(SuiteContext ctx) {
        Settings s = ctx.settings();
        SettingsPage p = new SettingsPage();
        p.block("Platform authentication", SettingsPage.Kind.BOTH,
                "You can configure OpenTRAP to carry out platform authentication to destination web servers automatically (Basic, NTLM, Digest). Use these settings to manage your platform authentication credentials, per destination host.",
                () -> { s.setBool("auth.platform", true); s.set("auth.platform.rows", ""); s.setBool("auth.prompt", false); },
                SettingsPage.overrideRow(s, "auth.overrideProject"),
                SettingsPage.check(s, "auth.platform", true, "Do platform authentication"),
                opentrap.ui.Sections.gap(5),
                new KeyedTable(s, "auth.platform.rows", new String[]{"Enabled", "Destination host", "Type", "Username", "Password", "Domain", "Domain hostname"}, 150)
                        .hide("Password").size(510, 150).buttons(87, 32, 10).widths(60, 149, 72, 60, 60, 109),
                opentrap.ui.Sections.gap(5),
                SettingsPage.check(s, "auth.prompt", false, "Prompt for credentials on platform authentication failure"));
        p.block("Timeouts", SettingsPage.Kind.PROJECT,
                "Use these settings to specify the timeouts to be used for various network tasks. Values are in seconds. If an option is set to zero or left blank, then that function will never time out, however long it takes.",
                () -> { s.setInt("timeout.connect", 120); s.setInt("timeout.read", 120); s.setInt("timeout.openEnded", 10); s.setInt("timeout.dns", 300); s.setInt("timeout.dnsFailed", 60); },
                OptionsPage.fieldRow("Connect:", SettingsPage.number(s, "timeout.connect", 120, 6), ""),
                OptionsPage.fieldRow("Normal:", SettingsPage.number(s, "timeout.read", 120, 6), ""),
                OptionsPage.fieldRow("Open-ended responses:", SettingsPage.number(s, "timeout.openEnded", 10, 6), ""),
                OptionsPage.fieldRow("Domain name resolution:", SettingsPage.number(s, "timeout.dns", 300, 6), ""),
                OptionsPage.fieldRow("Failed domain name resolution:", SettingsPage.number(s, "timeout.dnsFailed", 60, 6), ""));
        p.block("Upstream proxy servers", SettingsPage.Kind.BOTH,
                "Send requests for particular destination hosts through another proxy, with authentication if it needs it.",
                null,
                SettingsPage.overrideRow(s, "upstream.overrideProject"),
                new opentrap.proxy.UpstreamProxyPanel(ctx));
        JCheckBox useSocks = SettingsPage.check(s, "socks.enabled", false, "Use SOCKS proxy");
        JLabel socksStatus = Ui.label(s.get("socks.host", "").isEmpty() ? "No proxy configured." : "SOCKS proxy: " + s.get("socks.host", "") + ":" + s.get("socks.port", "1080"));
        JButton configure = Ui.button("Configure", "set the SOCKS proxy host, port and credentials");
        configure.addActionListener(e -> {
            JTextField host = Ui.field(s.get("socks.host", "")), port = Ui.shortField(s.get("socks.port", "1080")), user = Ui.field(s.get("socks.user", ""));
            JPasswordField pass = Ui.passwordField(s.get("socks.password", ""));
            pass.setFont(Ui.PLAIN);
            JCheckBox dns = Ui.check("Do DNS lookups over SOCKS proxy", s.getBool("socks.dns", true));
            JPanel form = Ui.vbox(Ui.form("Host:", host, "Port:", port, "Username:", user, "Password:", pass), dns);
            form.setBorder(Ui.pad(10, 10, 10, 10));
            if (JOptionPane.showConfirmDialog(configure, form, "SOCKS proxy", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
            s.set("socks.host", host.getText().strip()); s.set("socks.port", port.getText().strip()); s.set("socks.user", user.getText().strip());
            s.set("socks.password", new String(pass.getPassword())); s.setBool("socks.dns", dns.isSelected());
            socksStatus.setText(host.getText().isBlank() ? "No proxy configured." : "SOCKS proxy: " + host.getText().strip() + ":" + port.getText().strip());
        });
        p.block("SOCKS proxy", SettingsPage.Kind.BOTH,
                "Route all outgoing connections through a SOCKS proxy. Hosts listed below bypass it.",
                () -> SettingsPage.clearPrefix(s, "socks."),
                SettingsPage.overrideRow(s, "socks.overrideProject"),
                useSocks, Ui.row(socksStatus, configure),
                Ui.note("If you want certain hosts to bypass the SOCKS proxy, specify them here."),
                new KeyedTable(s, "socks.bypass", new String[]{"Host"}, 90, "Add", "Remove", "Paste URL", "Load ..."));
        return p;
    }

    public static SettingsPage dns(SuiteContext ctx) {
        Settings s = ctx.settings();
        SettingsPage p = new SettingsPage();
        JRadioButton[] r = SettingsPage.radios(s, "dns.mode", "system", new String[]{"system", "ipv4", "ipv6"},
                "Use system's default behavior", "Prefer IPv4", "Prefer IPv6");
        p.block("Preferred IP version for DNS resolution", SettingsPage.Kind.PROJECT,
                "Use this setting to choose how OpenTRAP prioritizes IP addresses during DNS lookups.",
                () -> { s.set("dns.mode", "system"); r[0].setSelected(true); }, r[0], r[1], r[2]);
        p.block("Hostname resolution overrides", SettingsPage.Kind.PROJECT,
                "Use these settings to specify mappings of hostnames to IP addresses.",
                null, new KeyedTable(s, "dns.overrides", new String[]{"Enabled", "Hostname", "IP address"}, 150)
                        .size(360, 150).widths(60, 149, 150));
        return p;
    }

    public static SettingsPage tls(SuiteContext ctx) {
        Settings s = ctx.settings();
        SettingsPage p = new SettingsPage();
        JRadioButton[] r = SettingsPage.radios(s, "tls.protocols", "all", new String[]{"all", "default", "custom"},
                "Use all supported protocols and ciphers of your Java installation",
                "Use the default protocols and ciphers of your Java installation",
                "Use custom protocols and ciphers");
        p.block("TLS negotiation", SettingsPage.Kind.PROJECT,
                "Use these settings to control the TLS protocols and ciphers that OpenTRAP uses when performing TLS negotiation with upstream "
              + "servers. Use these settings with caution, as misconfiguration may break your outgoing TLS connections.",
                () -> { SettingsPage.clearPrefix(s, "tls."); r[0].setSelected(true); },
                opentrap.ui.Sections.caption("TLS trust"),
                SettingsPage.check(s, "tls.verifyUpstream", false, "Verify upstream TLS"),
                opentrap.ui.Sections.gap(5),
                r[0], r[1], r[2],
                opentrap.ui.Sections.gap(10),
                opentrap.ui.Sections.caption("TLS negotiation workarounds"),
                SettingsPage.check(s, "tls.unsafeRenegotiation", false, "Allow unsafe renegotiation (required for some client certificates)"),
                SettingsPage.check(s, "tls.noSessionResume", false, "Disable TLS session resume"));
        p.block("Client TLS certificates", SettingsPage.Kind.BOTH,
                "Use these settings to configure the client TLS certificates that OpenTRAP will use when a destination host requests one. You can "
              + "configure multiple certificates, and specify the hosts for which each certificate should be used. When a host requests a client "
              + "TLS certificate, OpenTRAP uses the first certificate in the list whose host configuration matches the name of the host being contacted.",
                null,
                SettingsPage.overrideRow(s, "tls.client.overrideProject"),
                new KeyedTable(s, "tls.client.rows", new String[]{"Enabled", "Host", "Type", "Alias", "Subject", "Issuer", "Intermediate CA", "Key"}, 150, "Add", "Remove", "Up", "Down")
                        .size(672, 150).widths(48, 96, 36, 72, 119, 120, 119, 61));
        p.restoreMark().block("Server TLS certificates", SettingsPage.Kind.PROJECT,
                "This panel shows a list of the unique TLS certificates received from web servers. Double-click an item to show the full details of the certificate.",
                () -> s.remove("tls.server.rows"),
                new KeyedTable(s, "tls.server.rows", new String[]{"Host", "Name", "Issuer"}, 150, "Remove").size(540, 150));
        p.block("Custom CA certificates", SettingsPage.Kind.USER,
                "Additional certificate authorities to trust when verifying upstream TLS.",
                null, new KeyedTable(s, "tls.ca.rows", new String[]{"Name"}, 150, "Add", "Remove").size(360, 150));
        p.block("Java TLS settings", SettingsPage.Kind.USER,
                "Low-level settings of the Java runtime's TLS stack. Both need a restart to take effect.",
                () -> { s.setBool("tls.java.unblockAlgorithms", true); s.setBool("tls.java.disableSni", false); },
                SettingsPage.check(s, "tls.java.unblockAlgorithms", true, "Enable algorithms blocked by Java security policy (requires restart)"),
                SettingsPage.check(s, "tls.java.disableSni", false, "Disable Java SNI extension (requires restart)"));
        return p;
    }

    public static SettingsPage http(SuiteContext ctx) {
        Settings s = ctx.settings();
        SettingsPage p = new SettingsPage();
        p.block("Allowed redirect types", SettingsPage.Kind.PROJECT,
                "Use these settings to control the redirection types that OpenTRAP uses in situations where it is configured to follow redirections.",
                () -> SettingsPage.clearPrefix(s, "http.redirect."),
                opentrap.ui.Sections.text("When following redirections, understand the following types:"),
                opentrap.ui.Sections.gap(5),
                SettingsPage.check(s, "http.redirect.3xx", true, "3xx status code with Location header"),
                SettingsPage.check(s, "http.redirect.refreshHeader", true, "Refresh header"),
                SettingsPage.check(s, "http.redirect.metaRefresh", true, "Meta refresh tag"),
                SettingsPage.check(s, "http.redirect.javascript", false, "JavaScript-driven"),
                SettingsPage.check(s, "http.redirect.anyLocation", false, "Any status code with Location header"));
        // The same tables as the target scope, over the URLs whose responses do not end.
        opentrap.ui.ScopeEditor streaming = new opentrap.ui.ScopeEditor(ctx, ctx.streamingScope(), "http.streaming.advanced", true);
        ctx.addScopeListener(ctx::saveDropScope);
        p.block("Streaming responses", SettingsPage.Kind.PROJECT,
                "Use these settings to specify which URLs return \"streaming\" responses, which do not terminate.",
                () -> { SettingsPage.clearPrefix(s, "http.streaming."); streaming.refresh(); },
                opentrap.ui.Sections.text("OpenTRAP handles streaming responses differently depending on the tool:\n"
                        + "\u2022 Proxy passes these responses straight through to the client as data is received.\n"
                        + "\u2022 Repeater updates the response panel in real time as data is received. You can set a timeout under Tools > Repeater > Streaming responses timeout.\n"
                        + "\u2022 Other tools ignore streaming responses and close the connection.", 1),
                opentrap.ui.Sections.gap(5),
                streaming,
                opentrap.ui.Sections.gap(10),
                SettingsPage.check(s, "http.streaming.store", true, "Store streaming responses (may result in large temp files)"),
                SettingsPage.check(s, "http.streaming.stripChunked", true, "Strip chunked encoding metadata in streaming responses"),
                SettingsPage.check(s, "http.streaming.eventStream", true, "<html>Treat responses with the <code>text/event-stream</code> MIME type as streaming</html>"));
        p.block("Status 100 response handling", SettingsPage.Kind.PROJECT,
                "How interim 100 Continue responses are treated.",
                () -> { s.setBool("http.100.understand", true); s.setBool("http.100.remove", false); },
                SettingsPage.check(s, "http.100.understand", true, "Understand 100 Continue responses"),
                SettingsPage.check(s, "http.100.remove", false, "Remove 100 Continue headers"));
        p.block("HTTP/1", SettingsPage.Kind.PROJECT, "Connection reuse for HTTP/1.",
                () -> s.setBool("http.keepAlive", false),
                SettingsPage.check(s, "http.keepAlive", false, "Use keep-alive for HTTP/1 if the server supports it"));
        p.block("HTTP/2", SettingsPage.Kind.PROJECT, "Whether the tools speak HTTP/2 to servers that offer it over TLS.",
                () -> s.setBool("http.http2", true),
                SettingsPage.check(s, "http.http2", true, "Default to HTTP/2 if the server supports it"));
        p.block("Response handling", SettingsPage.Kind.PROJECT, "What the tools do with response bodies and rendered pages.",
                () -> { s.setBool("http.unpackGzip", true); s.setBool("render.allowHttp", false); },
                SettingsPage.check(s, "http.unpackGzip", true, "Unpack gzip / deflate in responses"),
                SettingsPage.check(s, "render.allowHttp", false, "Allow the renderer to make HTTP requests (for images, etc.)"));
        return p;
    }
}
