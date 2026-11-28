package opentrap.repeater;

import opentrap.core.*;
import opentrap.ui.*;

import javax.swing.*;
import java.awt.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Manual request editing and reissue, one numbered tab per request. */
public class RepeaterTool implements ToolModule {

    private SuiteContext ctx;
    private final JTabbedPane tabs = new JTabbedPane();
    private final AtomicInteger counter = new AtomicInteger(0);
    private boolean followRedirects = false;
    private boolean updateContentLength = true;

    public RepeaterTool() {}

    @Override public String name() { return "repeater"; }

    @Override public void init(SuiteContext ctx) {
        this.ctx = ctx;
        ctx.registerSink("repeater", (svc, req, resp, cap) ->
            SwingUtilities.invokeLater(() -> newTab(svc, req, cap)));
        SettingsDialog.register("Repeater", this::settingsPane);
        opentrap.ui.TabStrip.tabMenu(tabs, this::tabMenu, c -> renameTab(tabs.indexOfComponent(c)));
        // Remember a closed tab's request so it can be reopened.
        tabs.addContainerListener(new java.awt.event.ContainerAdapter() {
            @Override public void componentRemoved(java.awt.event.ContainerEvent e) {
                if (restoring || !(e.getChild() instanceof RepeaterTab t)) return;
                closed.push(new Closed(t.service(), t.reqEditor.bytes()));
                while (closed.size() > 20) closed.removeLast();
            }
        });
    }

    /** A closed tab's target and request, kept so the tab can be reopened. */
    private record Closed(HttpService svc, byte[] request) {}
    private final java.util.ArrayDeque<Closed> closed = new java.util.ArrayDeque<>();
    private boolean restoring;

    private void renameTab(int i) {
        if (i < 0) return;
        String name = JOptionPane.showInputDialog(ctx.frame(), "enter the new tab name", tabs.getTitleAt(i));
        if (name != null && !name.isBlank()) opentrap.ui.TabStrip.rename(tabs, i, name.trim());
    }

    private void reopenClosed() {
        Closed c = closed.poll();
        if (c != null) newTab(c.svc(), new HttpMessage(c.request()), null);
    }

    /** Every request tab, in order (the "+" tab is not one). */
    private java.util.List<RepeaterTab> requestTabs() {
        java.util.List<RepeaterTab> out = new java.util.ArrayList<>();
        for (int i = 0; i < tabs.getTabCount(); i++) {
            if (tabs.getComponentAt(i) instanceof RepeaterTab t) out.add(t);
        }
        return out;
    }

    private void closeTabs(java.util.function.Predicate<RepeaterTab> which) {
        for (RepeaterTab t : requestTabs()) {
            if (which.test(t) && opentrap.ui.TabStrip.count(tabs) > 1) tabs.remove(t);
        }
    }

    /**
     * Send every tab's request one after another, each on its own connection,
     * waiting for a response before the next is sent. This is what a multi-step
     * process (log in, then act) needs.
     */
    private void sendAllInSequence() {
        java.util.List<RepeaterTab> all = requestTabs();
        Thread t = new Thread(() -> {
            for (RepeaterTab tab : all) {
                try {
                    SwingUtilities.invokeAndWait(tab::send);
                    Thread w = tab.worker;
                    if (w != null) w.join();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Exception e) {
                    Debug.log("repeater sequence: " + e);
                }
            }
        }, "repeater-sequence");
        t.setDaemon(true);
        t.start();
    }

    /** Send every tab's request at the same moment, each on its own connection. */
    private void sendAllInParallel() {
        for (RepeaterTab tab : requestTabs()) tab.send();
    }

    /** The right-click menu of one tab's header. */
    private JPopupMenu tabMenu(Component c) {
        JPopupMenu m = new JPopupMenu();
        if (!(c instanceof RepeaterTab tab)) return m;
        int index = tabs.indexOfComponent(tab);
        add(m, "Rename tab", () -> renameTab(index));
        add(m, "Duplicate tab", () -> newTab(tab.service(), new HttpMessage(tab.reqEditor.bytes()), null));
        m.addSeparator();
        add(m, "Send all tabs in sequence (separate connections)", this::sendAllInSequence);
        add(m, "Send all tabs in parallel", this::sendAllInParallel);
        m.addSeparator();
        JMenuItem close = add(m, "Close tab", () -> closeTabs(t -> t == tab));
        JMenuItem others = add(m, "Close other tabs", () -> closeTabs(t -> t != tab));
        JMenuItem left = add(m, "Close tabs to the left",
                () -> closeTabs(t -> tabs.indexOfComponent(t) < tabs.indexOfComponent(tab)));
        JMenuItem right = add(m, "Close tabs to the right",
                () -> closeTabs(t -> tabs.indexOfComponent(t) > tabs.indexOfComponent(tab)));
        JMenuItem reopen = add(m, "Reopen closed tab", this::reopenClosed);
        boolean many = opentrap.ui.TabStrip.count(tabs) > 1;
        close.setEnabled(many);
        others.setEnabled(many);
        left.setEnabled(index > 0);
        right.setEnabled(index < requestTabs().size() - 1);
        reopen.setEnabled(!closed.isEmpty());
        return m;
    }

    private static JMenuItem add(JPopupMenu m, String text, Runnable action) {
        JMenuItem mi = new JMenuItem(text);
        mi.setFont(Ui.PLAIN);
        mi.addActionListener(e -> action.run());
        m.add(mi);
        return mi;
    }

    @Override public Tab[] tabs() {
        tabs.setFont(Ui.PLAIN);
        if (tabs.getTabCount() == 0) newTab(new HttpService("127.0.0.1", 80, false),
                new HttpMessage(Bytes.bytes("GET / HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n")), null);
        return new Tab[]{ new Tab("repeater", opentrap.ui.TabStrip.wrap(tabs, () -> newTab(new HttpService("127.0.0.1", 80, false),
                new HttpMessage(Bytes.bytes("GET / HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n")), null))) };
    }

    @Override public java.io.Serializable saveState() {
        java.util.ArrayList<TabState> out = new java.util.ArrayList<>();
        for (int i = 0; i < tabs.getTabCount(); i++) {
            if (tabs.getComponentAt(i) instanceof RepeaterTab rt) {
                TabState s = new TabState();
                s.title = tabs.getTitleAt(i);
                s.host = rt.hostField.getText();
                try { s.port = Integer.parseInt(rt.portField.getText().trim()); } catch (Exception e) { s.port = 80; }
                s.secure = rt.sslBox.isSelected();
                s.req = rt.reqEditor.message().raw();
                s.resp = rt.respEditor.message().raw();
                out.add(s);
            }
        }
        return out.isEmpty() ? null : out;
    }

    @Override public void restoreState(java.io.Serializable state) {
        if (!(state instanceof java.util.List<?> list) || list.isEmpty()) return;
        restoring = true;
        try { tabs.removeAll(); } finally { restoring = false; }
        for (Object o : list) {
            if (!(o instanceof TabState s)) continue;
            HttpService svc = new HttpService(s.host == null ? "127.0.0.1" : s.host, s.port, s.secure);
            newTab(svc, new HttpMessage(s.req == null ? new byte[0] : s.req), s.title);
            if (tabs.getComponentAt(tabs.getTabCount() - 1) instanceof RepeaterTab rt
                    && s.resp != null && s.resp.length > 0) {
                rt.respEditor.setMessage(svc, new HttpMessage(s.resp), rt.reqEditor.message());
            }
        }
    }

    private static final class TabState implements java.io.Serializable {
        private static final long serialVersionUID = 1L;
        String title; String host; int port; boolean secure; byte[] req; byte[] resp;
    }

    @Override public boolean alwaysTabbed() { return false; }

    @Override public JMenu[] menus() {
        JMenu menu = new JMenu("repeater");
        JMenuItem nt = new JMenuItem("New tab");
        nt.addActionListener(e -> newTab(new HttpService("127.0.0.1", 80, false),
                new HttpMessage(Bytes.bytes("GET / HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n")), null));
        JMenuItem dt = new JMenuItem("Delete tab");
        dt.addActionListener(e -> { if (tabs.getTabCount() > 1) tabs.remove(tabs.getSelectedIndex()); });
        JMenuItem rt = new JMenuItem("Rename tab");
        rt.addActionListener(e -> renameTab(tabs.getSelectedIndex()));
        JMenuItem dup = new JMenuItem("Duplicate tab");
        dup.addActionListener(e -> {
            if (tabs.getSelectedComponent() instanceof RepeaterTab t)
                newTab(t.service(), new HttpMessage(t.reqEditor.bytes()), null);
        });
        JMenuItem reopen = new JMenuItem("Reopen closed tab");
        reopen.addActionListener(e -> reopenClosed());
        JMenuItem seq = new JMenuItem("Send all tabs in sequence (separate connections)");
        seq.addActionListener(e -> sendAllInSequence());
        JMenuItem par = new JMenuItem("Send all tabs in parallel");
        par.addActionListener(e -> sendAllInParallel());
        JMenuItem st = new JMenuItem("Repeater settings");
        st.addActionListener(e -> SettingsDialog.open(
                ctx.frame() instanceof Window w ? w : null, ctx, "Repeater"));
        for (JMenuItem m : new JMenuItem[]{nt, dt, rt, dup, reopen, seq, par, st}) m.setFont(Ui.PLAIN);
        menu.add(nt); menu.add(dt); menu.add(rt); menu.add(dup); menu.add(reopen);
        menu.addSeparator();
        menu.add(seq); menu.add(par);
        menu.addSeparator();
        menu.add(st);
        return new JMenu[]{ menu };
    }

    /** Settings > Repeater: how a reissued request is prepared and followed. */
    private JComponent settingsPane() {
        OptionsPage page = new OptionsPage();
        JCheckBox ucl = Ui.check("update Content-Length", updateContentLength);
        ucl.addActionListener(e -> updateContentLength = ucl.isSelected());
        JCheckBox fr = Ui.check("follow redirects", followRedirects);
        fr.addActionListener(e -> followRedirects = fr.isSelected());
        page.section("Request handling",
                Ui.note("Applies to every Repeater tab. Content-Length is recomputed from the "
                        + "edited body before the request is sent; redirects are followed to "
                        + "their final response when enabled."),
                ucl, fr);
        return page;
    }

    private void newTab(HttpService svc, HttpMessage req, String caption) {
        if (svc == null) svc = new HttpService("127.0.0.1", 80, false);
        if (req == null) req = new HttpMessage(Bytes.bytes("GET / HTTP/1.1\r\nHost: " + svc.host() + "\r\n\r\n"));
        RepeaterTab tab = new RepeaterTab(svc, req);
        String title = caption != null && !caption.isBlank() ? caption : String.valueOf(counter.incrementAndGet());
        tabs.addTab(title, tab);
        opentrap.ui.TabStrip.closable(tabs, tabs.indexOfComponent(tab));
        tabs.setSelectedComponent(tab);
    }

    private class RepeaterTab extends JPanel {
        private final MessageEditor reqEditor;
        private final MessageEditor respEditor;
        private final JTextField hostField;
        private final JTextField portField;
        private final JCheckBox sslBox;
        private final JComboBox<HttpMode> modeCombo = Ui.combo(HttpMode.values());
        private final JLabel status = Ui.label("ready");
        private final JLabel lengthLabel = Ui.label("length: 0");
        private final JButton go = Ui.primaryButton("Send", "send the request");
        private final JButton cancel = Ui.button("Cancel");
        private final JButton prev = Ui.button("<", "previous request/response in this tab");
        private final JButton next = Ui.button(">", "next request/response in this tab");
        private final JLabel histLabel = Ui.label("");
        private JLabel targetLabel;
        private final JLabel versionChip = new JLabel("HTTP/1");
        private boolean overrideSni;
        private volatile Thread worker;

        private void refreshTarget() {
            String host = hostField.getText().trim();
            String port = portField.getText().trim();
            boolean tls = sslBox.isSelected();
            boolean defPort = (tls && "443".equals(port)) || (!tls && "80".equals(port));
            targetLabel.setText("Target: " + (tls ? "https://" : "http://") + host + (defPort ? "" : ":" + port));
        }

        /** "Configure target details": host, SNI override, port, HTTPS. */
        private void configureTarget() {
            JTextField host = Ui.field(hostField.getText());
            JCheckBox sni = Ui.check("Override SNI", overrideSni);
            JTextField port = Ui.shortField(portField.getText());
            JCheckBox https = Ui.check("Use HTTPS", sslBox.isSelected());
            https.addActionListener(e -> {
                String p = port.getText().trim();
                if (p.equals("80") && https.isSelected()) port.setText("443");
                else if (p.equals("443") && !https.isSelected()) port.setText("80");
            });
            JPanel form = Ui.vbox(Ui.note("Specify the details of the server to which the request will be sent."),
                    Ui.form("Host:", host), sni, Ui.form("Port:", port), https);
            form.setBorder(Ui.pad(10, 10, 10, 10));
            int ok = JOptionPane.showConfirmDialog(this, form, "Configure target details", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (ok != JOptionPane.OK_OPTION) return;
            hostField.setText(host.getText().trim());
            portField.setText(port.getText().trim());
            sslBox.setSelected(https.isSelected());
            overrideSni = sni.isSelected();
            refreshTarget();
        }

        /** The per-tab settings menu: the project defaults can be overridden here for this tab only. */
        private JPopupMenu tabSettingsMenu() {
            JPopupMenu m = new JPopupMenu();
            JPanel head = new JPanel(new BorderLayout(10, 0));
            head.setOpaque(false);
            head.setBorder(Ui.pad(4, 10, 4, 10));
            head.add(Ui.bold("Repeater settings for this tab"), BorderLayout.WEST);
            JButton restore = Ui.button("Restore global defaults");
            restore.addActionListener(e -> { tabUpdateCl = null; tabFollow = null; m.setVisible(false); });
            head.add(restore, BorderLayout.EAST);
            m.add(head);
            m.addSeparator();
            JCheckBoxMenuItem ucl = new JCheckBoxMenuItem("Update Content-Length", tabUpdateCl == null ? updateContentLength : tabUpdateCl);
            ucl.addActionListener(e -> tabUpdateCl = ucl.isSelected());
            JCheckBoxMenuItem unpack = new JCheckBoxMenuItem("Unpack compressed responses", true);
            JMenu follow = new JMenu("Follow redirections");
            ButtonGroup fg = new ButtonGroup();
            for (String o : new String[]{"Never", "On-site only", "In-scope only", "Always"}) {
                JRadioButtonMenuItem r = new JRadioButtonMenuItem(o, o.equals(tabFollow == null ? (followRedirects ? "Always" : "Never") : tabFollow));
                r.addActionListener(e -> tabFollow = o);
                fg.add(r); follow.add(r);
            }
            JCheckBoxMenuItem cookies = new JCheckBoxMenuItem("Process cookies in redirections", false);
            JCheckBoxMenuItem enforce = new JCheckBoxMenuItem("Enforce protocol choice on cross-domain redirections", false);
            JCheckBoxMenuItem normalize = new JCheckBoxMenuItem("Normalize HTTP/1 line endings", true);
            JCheckBoxMenuItem h1reuse = new JCheckBoxMenuItem("Enable HTTP/1 connection reuse", false);
            JCheckBoxMenuItem h2reuse = new JCheckBoxMenuItem("Enable HTTP/2 connection reuse", true);
            JCheckBoxMenuItem strip = new JCheckBoxMenuItem("Strip Connection header over HTTP/2", true);
            JCheckBoxMenuItem alpn = new JCheckBoxMenuItem("Allow HTTP/2 ALPN override", false);
            JMenu timeout = new JMenu("Streaming response timeout");
            ButtonGroup tg = new ButtonGroup();
            for (String o : new String[]{"30 seconds", "1 minute", "5 minutes", "10 minutes", "Never", "Custom..."}) {
                JRadioButtonMenuItem r = new JRadioButtonMenuItem(o, "10 minutes".equals(o));
                tg.add(r); timeout.add(r);
            }
            JMenu version = new JMenu("HTTP version");
            ButtonGroup vg = new ButtonGroup();
            for (HttpMode mode : HttpMode.values()) {
                JRadioButtonMenuItem r = new JRadioButtonMenuItem(String.valueOf(mode), mode == modeCombo.getSelectedItem());
                r.addActionListener(e -> modeCombo.setSelectedItem(mode));
                vg.add(r); version.add(r);
            }
            for (JMenuItem it : new JMenuItem[]{ucl, unpack, follow, cookies, enforce, normalize, h1reuse, h2reuse, strip, alpn, timeout, version}) { it.setFont(Ui.PLAIN); m.add(it); }
            return m;
        }

        /** A dropdown of this tab's history around the current position. */
        private void historyMenu(Component anchor, int dir) {
            JPopupMenu m = new JPopupMenu();
            int from = dir < 0 ? historyPos - 1 : historyPos + 1;
            for (int i = from; i >= 0 && i < history.size(); i += dir) {
                final int idx = i;
                Snapshot sn = history.get(i);
                String first = new String(sn.request(), java.nio.charset.StandardCharsets.ISO_8859_1).split("\\r?\\n", 2)[0];
                JMenuItem mi = new JMenuItem((i + 1) + ". " + Ui.truncate(first, 60));
                mi.setFont(Ui.PLAIN);
                mi.addActionListener(e -> navigate(idx - historyPos));
                m.add(mi);
            }
            if (m.getComponentCount() == 0) { JMenuItem none = new JMenuItem("No " + (dir < 0 ? "earlier" : "later") + " requests"); none.setEnabled(false); m.add(none); }
            m.show(anchor, 0, anchor.getHeight());
        }

        private Boolean tabUpdateCl;
        private String tabFollow;

        // Per-tab history of sends, with a browser-style position for back/forward.
        private record Snapshot(HttpService svc, byte[] request, HttpMessage response, String status, int length) {}
        private final java.util.List<Snapshot> history = new java.util.ArrayList<>();
        private int historyPos = -1;

        RepeaterTab(HttpService svc, HttpMessage req) {
            super(new BorderLayout());
            reqEditor = new MessageEditor(ctx, MessageEditor.REQUEST, true);
            respEditor = new MessageEditor(ctx, MessageEditor.RESPONSE, false);
            reqEditor.setMessage(svc, req);

            // Layout, as in the reference: Send, gear, Cancel, back / forward with
            // history menus and the AI-free toolbar on the left; the target with
            // its edit pencil, the HTTP version chip and help on the right.
            cancel.setEnabled(false);
            hostField = Ui.field(svc.host());
            portField = Ui.shortField(String.valueOf(svc.port()));
            sslBox = Ui.check("SSL", svc.secure());
            prev.setEnabled(false);
            next.setEnabled(false);
            prev.setIcon(opentrap.ui.Glyphs.chevron(14, opentrap.ui.Theme.ICON, 3));
            next.setIcon(opentrap.ui.Glyphs.chevron(14, opentrap.ui.Theme.ICON, 0));
            prev.setText(""); next.setText("");
            prev.addActionListener(e -> navigate(-1));
            next.addActionListener(e -> navigate(1));
            JButton prevMenu = opentrap.ui.Glyphs.button(opentrap.ui.Glyphs.chevron(12, opentrap.ui.Theme.ICON, 1), "Earlier requests in this tab", null);
            JButton nextMenu = opentrap.ui.Glyphs.button(opentrap.ui.Glyphs.chevron(12, opentrap.ui.Theme.ICON, 1), "Later requests in this tab", null);
            prevMenu.addActionListener(e -> historyMenu(prevMenu, -1));
            nextMenu.addActionListener(e -> historyMenu(nextMenu, 1));
            JButton gear = opentrap.ui.Glyphs.button(opentrap.ui.Glyphs.gear(), "Repeater settings for this tab", null);
            gear.addActionListener(e -> tabSettingsMenu().show(gear, 0, gear.getHeight()));
            modeCombo.setToolTipText("HTTP/1 is raw and byte-exact; HTTP/2 and auto use the JDK transport");

            JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 6));
            left.add(go);
            left.add(gear);
            left.add(cancel);
            left.add(prev); left.add(prevMenu);
            left.add(next); left.add(nextMenu);
            left.add(histLabel);

            targetLabel = Ui.bold("");
            refreshTarget();
            JButton pencil = opentrap.ui.Glyphs.button(opentrap.ui.Glyphs.pencil(), "Configure target details", this::configureTarget);
            JButton help = opentrap.ui.Glyphs.button(opentrap.ui.Glyphs.help(), "About Repeater", () -> JOptionPane.showMessageDialog(this,
                    "Edit the request on the left and press Send; the response arrives on the right.\n"
                  + "The arrows step through this tab's history; the pencil changes the target.", "Repeater", JOptionPane.INFORMATION_MESSAGE));
            JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 6));
            right.add(targetLabel);
            right.add(pencil);
            versionChip.setFont(Ui.PLAIN);
            versionChip.setForeground(Theme.MUTED);
            versionChip.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Theme.BORDER), Ui.pad(2, 8, 2, 8)));
            versionChip.setVisible(false);
            right.add(versionChip);
            right.add(help);

            JPanel north = new JPanel(new BorderLayout());
            north.add(left, BorderLayout.WEST);
            north.add(right, BorderLayout.EAST);
            add(north, BorderLayout.NORTH);

            JPanel reqPanel = new JPanel(new BorderLayout());
            reqPanel.add(bold(" Request"), BorderLayout.NORTH);
            reqPanel.add(reqEditor, BorderLayout.CENTER);
            JPanel respPanel = new JPanel(new BorderLayout());
            JPanel respHead = new JPanel(new BorderLayout());
            respHead.add(bold(" Response"), BorderLayout.WEST);
            respHead.add(opentrap.ui.LayoutIcons.create(this::setLayoutMode), BorderLayout.EAST);
            respPanel.add(respHead, BorderLayout.NORTH);
            respPanel.add(respEditor, BorderLayout.CENTER);
            // Request and response side by side.
            JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, reqPanel, respPanel);
            this.split = split;
            this.reqPanel = reqPanel;
            this.respPanel = respPanel;
            split.setResizeWeight(0.5);
            split.addComponentListener(new java.awt.event.ComponentAdapter() {
                private boolean set = false;
                @Override public void componentResized(java.awt.event.ComponentEvent e) {
                    if (!set && split.getWidth() > 0) { set = true; split.setDividerLocation(0.5); }
                }
            });
            split.setDividerSize(8);
            add(split, BorderLayout.CENTER);

            JPanel south = new JPanel(new BorderLayout());
            south.setBorder(Ui.pad(2, 6, 2, 6));
            status.setText("Ready");
            south.add(status, BorderLayout.CENTER);
            lengthLabel.setForeground(Theme.MUTED);
            south.add(lengthLabel, BorderLayout.EAST);
            add(south, BorderLayout.SOUTH);

            go.addActionListener(e -> send());
            cancel.addActionListener(e -> { if (worker != null) worker.interrupt(); });
        }

        private JSplitPane split;
        private JPanel reqPanel, respPanel;

        /** 0 side by side, 1 stacked, 2 one at a time (tabs). */
        private void setLayoutMode(int mode) {
            if (split == null) return;
            if (mode == 2) {
                JTabbedPane one = new JTabbedPane();
                one.setFont(Ui.PLAIN);
                split.setLeftComponent(new JPanel());
                split.setRightComponent(new JPanel());
                remove(split);
                one.addTab("Request", reqPanel);
                one.addTab("Response", respPanel);
                add(one, BorderLayout.CENTER);
                revalidate(); repaint();
                return;
            }
            for (Component c : getComponents()) if (c instanceof JTabbedPane) remove(c);
            split.setOrientation(mode == 0 ? JSplitPane.HORIZONTAL_SPLIT : JSplitPane.VERTICAL_SPLIT);
            split.setLeftComponent(reqPanel);
            split.setRightComponent(respPanel);
            if (split.getParent() != this) add(split, BorderLayout.CENTER);
            split.setDividerLocation(0.5);
            revalidate(); repaint();
        }

        private JLabel bold(String s) {
            JLabel l = Ui.bold(s);
            l.setBorder(Ui.pad(3, 2, 3, 2));
            return l;
        }

        /** The target as the tab currently has it; a bad port falls back to the scheme's default. */
        HttpService service() {
            int port;
            try { port = Integer.parseInt(portField.getText().trim()); }
            catch (NumberFormatException e) { port = sslBox.isSelected() ? 443 : 80; }
            return new HttpService(hostField.getText().trim(), port, sslBox.isSelected());
        }

        private void send() {
            HttpService svc;
            try {
                svc = new HttpService(hostField.getText().trim(),
                        Integer.parseInt(portField.getText().trim()), sslBox.isSelected());
            } catch (NumberFormatException ex) {
                status.setText("bad port number");
                return;
            }
            HttpMessage req = new HttpMessage(reqEditor.bytes());
            if ((tabUpdateCl != null ? tabUpdateCl : updateContentLength) && req.body().length > 0) req.updateContentLength();

            status.setText("waiting");
            go.setEnabled(false);
            cancel.setEnabled(true);

            worker = new Thread(() -> {
                try {
                    HttpClient.Options opt = new HttpClient.Options();
                    opt.updateContentLength = tabUpdateCl != null ? tabUpdateCl : updateContentLength;
                    opt.followRedirects = tabFollow != null ? !"Never".equals(tabFollow) : followRedirects;
                    opt.unpackGzip = true;
                    opt.session = ctx.sessions();
                    opt.sessionTool = "repeater";
                    opt.mode = (HttpMode) modeCombo.getSelectedItem();
                    long t0 = System.currentTimeMillis();
                    HttpClient.Result r = new HttpClient().send(svc, req, opt);
                    long ms = System.currentTimeMillis() - t0;
                    SwingUtilities.invokeLater(() -> {
                        go.setEnabled(true);
                        cancel.setEnabled(false);
                        if (!r.ok()) {
                            status.setText(r.error);
                            return;
                        }
                        respEditor.setMessage(svc, r.response, req);
                        versionChip.setText(r.response.startLine().startsWith("HTTP/2") ? "HTTP/2" : "HTTP/1");
                        versionChip.setVisible(true);
                        int redirs = r.redirectsFollowed;
                        String statusText = "done" + (redirs > 0 ? " (followed " + redirs + " redirect"
                                + (redirs == 1 ? "" : "s") + ")" : "") + "  " + ms + " ms";
                        status.setText(statusText);
                        lengthLabel.setText("length: " + r.response.length());
                        pushHistory(new Snapshot(svc, req.raw().clone(), r.response, statusText, r.response.length()));

                        LogEntry entry = new LogEntry("repeater", svc, req);
                        entry.setResponse(r.response);
                        entry.setRemoteIp(r.remoteIp);
                        entry.setDurationMillis(ms);
                        ctx.store().add(entry);
                        ctx.siteMapChanged(entry);
                    });
                } catch (Exception e) {
                    // Without this the Go button stays disabled and the tab
                    // reads "waiting" forever; nothing else would report it.
                    Debug.error("repeater request failed", e);
                    SwingUtilities.invokeLater(() -> {
                        go.setEnabled(true);
                        cancel.setEnabled(false);
                        status.setText("failed: " + e.getMessage());
                    });
                }
            }, "repeater-send");
            worker.setDaemon(true);
            worker.start();
        }

        /** Append a send to this tab's history, truncating any forward entries. */
        private void pushHistory(Snapshot s) {
            while (history.size() > historyPos + 1) history.remove(history.size() - 1);
            history.add(s);
            historyPos = history.size() - 1;
            updateNav();
        }

        private void navigate(int delta) {
            int target = historyPos + delta;
            if (target < 0 || target >= history.size()) return;
            historyPos = target;
            Snapshot s = history.get(historyPos);
            hostField.setText(s.svc().host());
            portField.setText(String.valueOf(s.svc().port()));
            sslBox.setSelected(s.svc().secure());
            refreshTarget();
            reqEditor.setMessage(s.svc(), new HttpMessage(s.request().clone()));
            if (s.response() != null) {
                respEditor.setMessage(s.svc(), s.response(), new HttpMessage(s.request().clone()));
                lengthLabel.setText("length: " + s.length());
            } else {
                respEditor.setMessage(s.svc(), new HttpMessage(new byte[0]));
            }
            status.setText(s.status());
            updateNav();
        }

        private void updateNav() {
            prev.setEnabled(historyPos > 0);
            next.setEnabled(historyPos >= 0 && historyPos < history.size() - 1);
            histLabel.setText(history.isEmpty() ? "" : (historyPos + 1) + "/" + history.size());
        }
    }
}
