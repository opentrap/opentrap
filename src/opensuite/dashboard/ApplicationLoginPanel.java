package opensuite.dashboard;

import opensuite.core.HttpService;
import opensuite.core.LogEntry;
import opensuite.core.SuiteContext;
import opensuite.engine.LoginFlow;
import opensuite.engine.LoginStore;
import opensuite.engine.ScanAuth;
import opensuite.ui.Glyphs;
import opensuite.ui.LibraryDialog;
import opensuite.ui.Theme;
import opensuite.ui.Ui;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The scan wizard's Application login step: how the scan stays logged in.
 *
 * <p>Three choices. The scan can ride on the session the user's browser has:
 * the cookies and tokens seen in the proxy history are listed, ticked, and
 * sent on the scanner's requests only. It can log in by itself with a
 * username and a password. Or it can send nothing. Under every choice sit
 * the session checks (requests that only work when logged in), the option
 * to leave log out links alone, and headers typed in by hand.
 */
public final class ApplicationLoginPanel extends JPanel {

    private final SuiteContext ctx;
    private final Supplier<List<String>> targets;

    private final JRadioButton useBrowser = Ui.radio("Use my browser's session (log in to the application in the browser first)", false);
    private final JRadioButton useCredentials = Ui.radio("Log in with a username and password", false);
    private final JRadioButton useNone = Ui.radio("Do not log in", true);
    private boolean chosenByHand;

    /** One header of the browser's session, with whether the scan is to send it. */
    private static final class Row {
        boolean use = true;
        ScanAuth.Header header;
        /** The cookie's name when the row is one cookie of the site's Cookie header; null for a header of its own. */
        String cookie;
        /** What Find needed made of it, or empty. */
        String needed = "";
        Row(ScanAuth.Header h) { header = h; }
        Row(ScanAuth.Header h, String cookie) { header = h; this.cookie = cookie; }
        String key() { return header.key() + (cookie == null ? "" : "\n" + cookie); }
    }
    private final List<Row> rows = new ArrayList<>();
    private final AbstractTableModel headerModel = new AbstractTableModel() {
        private final String[] cols = {"Send", "Site", "Header", "Value", "Login needs it"};
        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return cols.length; }
        @Override public String getColumnName(int c) { return cols[c]; }
        @Override public Class<?> getColumnClass(int c) { return c == 0 ? Boolean.class : String.class; }
        @Override public boolean isCellEditable(int r, int c) { return c == 0; }
        @Override public void setValueAt(Object v, int r, int c) { if (c == 0) { rows.get(r).use = Boolean.TRUE.equals(v); checkChanged(); } }
        @Override public Object getValueAt(int r, int c) {
            Row row = rows.get(r);
            return switch (c) {
                case 0 -> row.use;
                case 1 -> row.header.site();
                case 2 -> row.cookie == null ? row.header.name() : "Cookie: " + row.cookie;
                case 3 -> row.header.value();
                default -> row.needed;
            };
        }
    };
    private final JTable headerTable = new JTable(headerModel);
    private final JLabel headerNote = Ui.label("");
    private final JCheckBox follow = Ui.check("Take up a newer session when the browser gets one during the scan", true);

    private final List<LoginStore.Credentials> credentials = new ArrayList<>();
    private final AbstractTableModel credModel = new AbstractTableModel() {
        @Override public int getRowCount() { return credentials.size(); }
        @Override public int getColumnCount() { return 2; }
        @Override public String getColumnName(int c) { return c == 0 ? "Label" : "Username"; }
        @Override public Object getValueAt(int r, int c) { return c == 0 ? credentials.get(r).label : credentials.get(r).username; }
    };
    private final JTable credTable = new JTable(credModel);
    private final JLabel loginResult = Ui.label(" ");
    private final JTextField loginPage = Ui.field("", 34);

    private final List<ScanAuth.Header> extra = new ArrayList<>();
    private final AbstractTableModel extraModel = new AbstractTableModel() {
        @Override public int getRowCount() { return extra.size(); }
        @Override public int getColumnCount() { return 2; }
        @Override public String getColumnName(int c) { return c == 0 ? "Header" : "Value"; }
        @Override public Object getValueAt(int r, int c) { return c == 0 ? extra.get(r).name() : extra.get(r).value(); }
    };
    private final JTable extraTable = new JTable(extraModel);

    /** The session checks: each a real request, with what this application answered to it with and without the session. */
    private final List<ScanAuth.Check> checks = new ArrayList<>();
    private final AbstractTableModel checkModel = new AbstractTableModel() {
        private final String[] cols = {"Request", "Measured on this application", "Watches"};
        @Override public int getRowCount() { return checks.size(); }
        @Override public int getColumnCount() { return cols.length; }
        @Override public String getColumnName(int c) { return cols[c]; }
        @Override public Object getValueAt(int r, int c) {
            ScanAuth.Check k = checks.get(r);
            return switch (c) {
                case 0 -> k.request.method() + " " + k.service.url() + k.request.requestTarget()
                        + (k.text.isEmpty() ? "" : "  (contains \"" + k.text + "\")");
                case 1 -> k.measured.isEmpty() ? "not tried yet: press Test" : (k.usable ? "" : "Not usable: ") + k.measured.replaceFirst("^this application ", "");
                default -> watches(k);
            };
        }
    };
    private final JTable checkTable = new JTable(checkModel);
    private final JLabel checkNote = Ui.label(" ");
    private final JCheckBox skipLogout = Ui.check("Leave log out links alone", true);
    private final JCheckBox skipLoops = Ui.check("Stop the crawl going round in circles: skip made-up addresses that are not real pages", true);

    // What the Options window sets. Each part of keeping a scan logged in can be switched off by itself.
    private boolean monitor = true, pauseOnLoss = true, checkEach = true, relogin = true;
    private String inProof = "", outProof = "";
    private final List<String> avoid = new ArrayList<>();
    private final JLabel optionsLabel = Ui.label("");
    private final DefaultListModel<String> avoidModel = new DefaultListModel<>();
    private final JList<String> avoidList = new JList<>(avoidModel);

    private final CardLayout cards = new CardLayout();
    private final JPanel body = new JPanel(cards);
    private final JPanel common;

    public ApplicationLoginPanel(SuiteContext ctx, Supplier<List<String>> targets) {
        super(new BorderLayout(0, 10));
        this.ctx = ctx;
        this.targets = targets;
        setOpaque(false);
        ButtonGroup g = new ButtonGroup();
        g.add(useBrowser); g.add(useCredentials); g.add(useNone);
        add(Ui.vbox(useBrowser, useCredentials, useNone), BorderLayout.NORTH);

        body.setOpaque(false);
        body.add(browserCard(), "browser");
        body.add(credentialsCard(), "credentials");
        JPanel none = new JPanel(new BorderLayout());
        none.setOpaque(false);
        none.add(Ui.note("The scan sends no session of its own. Pages behind a login are not reached."), BorderLayout.NORTH);
        body.add(none, "none");
        add(body, BorderLayout.CENTER);
        common = commonPanel();
        add(common, BorderLayout.SOUTH);

        java.awt.event.ActionListener pick = e -> { chosenByHand = true; showMode(); };
        useBrowser.addActionListener(pick); useCredentials.addActionListener(pick); useNone.addActionListener(pick);
        showMode();
    }

    private void showMode() {
        cards.show(body, useBrowser.isSelected() ? "browser" : useCredentials.isSelected() ? "credentials" : "none");
        boolean session = !useNone.isSelected();
        for (Component c : checkParts) c.setEnabled(session);
        showOptionsLabel();
        showCheck();
    }

    // ------------------------------------------------------- browser session

    private JComponent browserCard() {
        Ui.styleTable(headerTable);
        headerTable.getColumnModel().getColumn(0).setMaxWidth(Ui.em(52));
        headerTable.getColumnModel().getColumn(1).setPreferredWidth(190);
        headerTable.getColumnModel().getColumn(2).setPreferredWidth(110);
        headerTable.getColumnModel().getColumn(3).setPreferredWidth(340);
        headerTable.getColumnModel().getColumn(4).setPreferredWidth(90);
        JButton refresh = Ui.button("Refresh", "read the proxy history again");
        refresh.addActionListener(e -> refresh());
        JPanel top = new JPanel(new BorderLayout(8, 0));
        top.setOpaque(false);
        top.add(headerNote, BorderLayout.CENTER);
        JButton needed = Ui.button("Find needed", "try the session check without each cookie and header in turn, to see which the login depends on");
        needed.addActionListener(e -> findNeeded(needed));
        top.add(Ui.row(needed, refresh), BorderLayout.EAST);
        JScrollPane sp = Ui.scroll(headerTable);
        sp.setPreferredSize(new Dimension(200, 110));
        JPanel p = new JPanel(new BorderLayout(0, 6));
        p.setOpaque(false);
        p.add(top, BorderLayout.NORTH);
        p.add(sp, BorderLayout.CENTER);
        follow.setOpaque(false);
        p.add(follow, BorderLayout.SOUTH);
        return p;
    }

    /** The services the scan is aimed at, and any other in-scope service the browser has used. */
    private Set<String> sites() {
        Set<String> out = new LinkedHashSet<>();
        for (String url : targets.get()) {
            HttpService s = HttpService.parse(url.trim());
            if (s != null) out.add(s.url());
        }
        if (ctx != null && !ctx.scope().isEmpty()) {
            List<LogEntry> all = ctx.store().all();
            for (int i = all.size() - 1, looked = 0; i >= 0 && looked < 3000; i--, looked++) {
                LogEntry e = all.get(i);
                if (!"proxy".equals(e.tool()) || e.service() == null || out.contains(e.service().url())) continue;
                try { if (ctx.scope().isInScope(e.service(), "/")) out.add(e.service().url()); } catch (RuntimeException ignored) { }
            }
        }
        return out;
    }

    /**
     * Read the browser's session from the proxy history again. Called when
     * the step is shown, so it reflects the targets typed in and whatever
     * the browser has done since.
     */
    public void refresh() {
        if (ctx == null) return;
        Set<String> sites = sites();
        List<ScanAuth.Header> found = ScanAuth.capture(ctx.store().all(), sites, 0);
        java.util.Map<String, Boolean> was = new java.util.HashMap<>();
        java.util.Map<String, String> needed = new java.util.HashMap<>();
        for (Row r : rows) { was.put(r.key(), r.use); needed.put(r.key(), r.needed); }
        rows.clear();
        for (ScanAuth.Header h : found) {
            List<Row> made = new ArrayList<>();
            // Each cookie has a row of its own, so one can be left out.
            if (h.name().equalsIgnoreCase("cookie"))
                for (java.util.Map.Entry<String, String> ck : ScanAuth.parseCookies(h.value()).entrySet())
                    made.add(new Row(new ScanAuth.Header(h.site(), "Cookie", ck.getValue()), ck.getKey()));
            else made.add(new Row(h));
            for (Row r : made) {
                r.use = was.getOrDefault(r.key(), Boolean.TRUE);
                r.needed = needed.getOrDefault(r.key(), "");
                rows.add(r);
            }
        }
        headerModel.fireTableDataChanged();
        headerNote.setText(sites.isEmpty() ? "Enter the URLs to scan first."
                : rows.isEmpty() ? "No session seen yet for " + String.join(", ", sites) + ". Log in to it in the browser, then press Refresh."
                : "Seen in your browsing. The scanner's requests carry the ticked headers; nothing else in Open Suite is changed.");
        if (!chosenByHand) {
            if (!rows.isEmpty()) useBrowser.setSelected(true); else if (useBrowser.isSelected()) useNone.setSelected(true);
        }
        showMode();
    }

    private List<ScanAuth.Header> ticked() { return tickedWithout(null); }

    /** The ticked headers, the ticked cookies of a site put back into one Cookie header, leaving one row out. */
    private List<ScanAuth.Header> tickedWithout(Row left) {
        List<ScanAuth.Header> out = new ArrayList<>();
        java.util.Map<String, java.util.Map<String, String>> jars = new java.util.LinkedHashMap<>();
        for (Row r : rows) {
            if (!r.use || r == left) continue;
            if (r.cookie == null) out.add(r.header);
            else jars.computeIfAbsent(r.header.site(), k -> new java.util.LinkedHashMap<>()).put(r.cookie, r.header.value());
        }
        List<ScanAuth.Header> cookies = new ArrayList<>();
        for (java.util.Map.Entry<String, java.util.Map<String, String>> j : jars.entrySet())
            cookies.add(new ScanAuth.Header(j.getKey(), "Cookie", ScanAuth.cookieHeader(j.getValue())));
        cookies.addAll(out);
        return cookies;
    }

    /**
     * Find out which of the ticked cookies and headers the login depends on:
     * the session check is sent with each one left out in turn, and the ones
     * it fails without are marked.
     */
    private void findNeeded(JButton button) {
        List<ScanAuth.Header> all = new ArrayList<>(extra);
        all.addAll(ticked());
        if (ticked().isEmpty()) { headerNote.setText("There is no session to try yet."); return; }
        button.setEnabled(false);
        final ScanAuth.Check given = checks.isEmpty() ? null : checks.get(0);
        Set<String> sites = sites();
        List<LogEntry> history = ctx.store().all();
        List<Row> tried = new ArrayList<>();
        for (Row r : rows) if (r.use) tried.add(r);
        new Thread(() -> {
            ScanAuth.Check use = null;
            java.util.Map<Row, String> result = new java.util.LinkedHashMap<>();
            String said;
            try {
                if (given != null && ScanAuth.distinguishes(given, all).startsWith("Good")) use = given;
                if (use == null)
                    for (ScanAuth.Check c : ScanAuth.candidatesAcross(history, sites, 6))
                        if (ScanAuth.distinguishes(c, all).startsWith("Good")) { use = c; break; }
                if (use == null) said = "No request was found that tells logged in from logged out, so this cannot be worked out.";
                else {
                    for (Row r : tried) {
                        List<ScanAuth.Header> rest = new ArrayList<>(extra);
                        rest.addAll(tickedWithout(r));
                        ScanAuth.State st = ScanAuth.run(use, rest).state();
                        result.put(r, st == ScanAuth.State.IN ? "no" : st == ScanAuth.State.OUT ? "yes" : "could not tell");
                    }
                    said = "Tried on " + use.request.method() + " " + use.request.requestTarget()
                            + ": \"yes\" marks what that page needs. Other pages may need more, so untick with care.";
                }
            } catch (RuntimeException ex) {
                said = "Could not be worked out: " + ex;
            }
            final String shown = said;
            SwingUtilities.invokeLater(() -> {
                for (java.util.Map.Entry<Row, String> e : result.entrySet()) e.getKey().needed = e.getValue();
                headerModel.fireTableDataChanged();
                headerNote.setText(shown);
                button.setEnabled(true);
            });
        }, "session-needed").start();
    }

    // ----------------------------------------------------------- credentials

    private JComponent credentialsCard() {
        Ui.styleTable(credTable);
        JButton neu = Ui.button("New"), edit = Ui.button("Edit"), delete = Ui.button("Delete");
        JButton test = Ui.button("Test login", "log in now with the selected credentials and show what comes back");
        neu.addActionListener(e -> { LoginStore.Credentials c = CredentialsDialog.show(this, null); if (c != null) { credentials.add(c); credModel.fireTableDataChanged(); credTable.setRowSelectionInterval(credentials.size() - 1, credentials.size() - 1); } });
        edit.addActionListener(e -> { int i = credTable.getSelectedRow(); if (i >= 0 && CredentialsDialog.show(this, credentials.get(i)) != null) credModel.fireTableDataChanged(); });
        delete.addActionListener(e -> { int i = credTable.getSelectedRow(); if (i >= 0) { credentials.remove(i); credModel.fireTableDataChanged(); } });
        test.addActionListener(e -> testLogin(test));
        JScrollPane sp = Ui.scroll(credTable);
        sp.setPreferredSize(new Dimension(200, 90));
        JPanel mid = new JPanel(new BorderLayout(6, 0));
        mid.setOpaque(false);
        mid.add(Ui.buttonColumn(neu, edit, delete, test), BorderLayout.WEST);
        mid.add(sp, BorderLayout.CENTER);
        JPanel links = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 0));
        links.setOpaque(false);
        links.add(link("Select from library", this::selectFromLibrary));
        links.add(link("Save to library", this::saveToLibrary));
        JPanel p = new JPanel(new BorderLayout(0, 6));
        p.setOpaque(false);
        p.add(Ui.note("The scan opens the login page in a browser without a window, fills in the selected credentials, "
                + "and does so again by itself whenever the session ends."), BorderLayout.NORTH);
        p.add(mid, BorderLayout.CENTER);
        loginPage.setToolTipText("The address of the page with the login form. Leave empty to have it found: "
                + "from the login you made in the browser, or from the forms at the target.");
        p.add(Ui.vbox(Ui.form("Login page (empty to find it):", loginPage), loginResult, links), BorderLayout.SOUTH);
        return p;
    }

    private LoginStore.Credentials selectedCredentials() {
        if (credentials.isEmpty()) return null;
        int i = credTable.getSelectedRow();
        return credentials.get(i >= 0 && i < credentials.size() ? i : 0);
    }

    private void testLogin(JButton button) {
        LoginStore.Credentials c = selectedCredentials();
        if (c == null) { loginResult.setText("Add the credentials first."); return; }
        Set<String> sites = sites();
        if (sites.isEmpty()) { loginResult.setText("Enter the URLs to scan first."); return; }
        button.setEnabled(false);
        loginResult.setText("Logging in...");
        List<LogEntry> history = ctx.store().all();
        HttpService first = HttpService.parse(sites.iterator().next());
        final String typed = loginPage.getText().strip();
        new Thread(() -> {
            String text;
            try {
                String url = typed;
                if (url.isEmpty()) {
                    LoginFlow.Template t = LoginFlow.fromHistory(history, sites, c.username, c.password);
                    if (t == null && first != null) t = LoginFlow.detect(first, "/");
                    if (t != null) url = t.pageUrl();
                }
                if (url.isEmpty()) text = "No login page was found. Give its address above.";
                else {
                    opensuite.engine.ZapEngine ze = opensuite.engine.ZapEngine.shared();
                    ze.start();
                    opensuite.engine.EngineLogin.Result r = opensuite.engine.EngineLogin.login(
                            ze.api(), ctx.settings(), sites, url, c.username, c.password);
                    text = !r.ok() ? "Not logged in: " + r.detail()
                            : "Logged in at " + url + (r.confirmed() ? "" : ", though no page was found that shows it worked");
                }
            } catch (Exception ex) {
                text = "Not logged in: " + (ex.getMessage() == null ? ex.toString() : ex.getMessage());
            }
            final String shown = text;
            SwingUtilities.invokeLater(() -> { loginResult.setText(shown); loginResult.setToolTipText(shown); button.setEnabled(true); });
        }, "login-test").start();
    }

    // ------------------------------------------------- common to both modes

    private final List<Component> checkParts = new ArrayList<>();

    private JPanel commonPanel() {
        JButton add = Ui.button("Add...", "pick requests that show the session is working: one for each host or part of the application");
        JButton drop = Ui.button("Remove", "take the selected check off the list");
        JButton find = Ui.button("Find", "try requests from your browsing on every host with a session, and list the ones that tell logged in from logged out");
        JButton test = Ui.button("Test", "send each check now with and without the session and show what this application answers");
        add.addActionListener(e -> addChecks(test));
        drop.addActionListener(e -> { int r = checkTable.getSelectedRow(); if (r >= 0) { checks.remove(r); checkModel.fireTableDataChanged(); showCheck(); } });
        find.addActionListener(e -> findChecks(find));
        test.addActionListener(e -> testChecks(test));
        checkParts.add(add); checkParts.add(drop); checkParts.add(find); checkParts.add(test); checkParts.add(checkTable);
        Ui.styleTable(checkTable);
        checkTable.getColumnModel().getColumn(0).setPreferredWidth(300);
        checkTable.getColumnModel().getColumn(1).setPreferredWidth(360);
        checkTable.getColumnModel().getColumn(2).setPreferredWidth(140);
        JScrollPane checkScroll = Ui.scroll(checkTable);
        checkScroll.setPreferredSize(new Dimension(200, 86));
        JPanel checkHead = new JPanel(new BorderLayout(8, 0));
        checkHead.setOpaque(false);
        checkHead.add(Ui.bold("Session checks"), BorderLayout.WEST);
        checkHead.add(Ui.row(add, drop, find, test), BorderLayout.EAST);
        JPanel checkRow = new JPanel(new BorderLayout(0, 4));
        checkRow.setOpaque(false);
        checkRow.add(checkHead, BorderLayout.NORTH);
        checkRow.add(checkScroll, BorderLayout.CENTER);

        Ui.styleTable(extraTable);
        JButton addHeader = Ui.button("Add"), remove = Ui.button("Remove");
        addHeader.addActionListener(e -> addExtra());
        remove.addActionListener(e -> { int i = extraTable.getSelectedRow(); if (i >= 0) { extra.remove(i); extraModel.fireTableDataChanged(); } });
        JScrollPane sp = Ui.scroll(extraTable);
        sp.setPreferredSize(new Dimension(200, 62));
        JPanel extraRow = new JPanel(new BorderLayout(6, 0));
        extraRow.setOpaque(false);
        extraRow.add(Ui.buttonColumn(addHeader, remove), BorderLayout.WEST);
        extraRow.add(sp, BorderLayout.CENTER);

        skipLogout.setOpaque(false);
        JButton options = Ui.button("Options...", "what the scan does about its session, and the addresses it leaves alone");
        options.addActionListener(e -> showOptions());
        checkParts.add(options);
        JPanel optionsRow = new JPanel(new BorderLayout(8, 0));
        optionsRow.setOpaque(false);
        optionsRow.add(optionsLabel, BorderLayout.CENTER);
        optionsRow.add(options, BorderLayout.EAST);
        showOptionsLabel();
        JButton select = Ui.button("Select...", "pick the pages this scan is not to request");
        JButton unselect = Ui.button("Remove", "let the scan request the selected page again");
        JButton addTyped = Ui.button("Add...", "type the addresses this scan is not to request");
        addTyped.addActionListener(e -> addAvoid());
        select.addActionListener(e -> selectAvoid());
        unselect.addActionListener(e -> {
            for (String v : avoidList.getSelectedValuesList()) { avoid.remove(v); avoidModel.removeElement(v); }
        });
        avoidList.setFont(Ui.PLAIN);
        avoidList.setVisibleRowCount(3);
        JScrollPane avoidScroll = Ui.scroll(avoidList);
        avoidScroll.setPreferredSize(new Dimension(200, 58));
        JPanel avoidHead = new JPanel(new BorderLayout(8, 0));
        avoidHead.setOpaque(false);
        avoidHead.add(Ui.bold("Out of scope for this scan"), BorderLayout.WEST);
        avoidHead.add(Ui.row(addTyped, select, unselect), BorderLayout.EAST);
        JPanel avoidRow = new JPanel(new BorderLayout(0, 4));
        avoidRow.setOpaque(false);
        avoidRow.add(avoidHead, BorderLayout.NORTH);
        avoidRow.add(avoidScroll, BorderLayout.CENTER);
        JLabel avoidNote = Ui.label("Add or select the log out pages, and anything else that ends your session, so the scan does not lose it.");
        avoidNote.setForeground(Theme.MUTED);
        skipLoops.setOpaque(false);
        skipLoops.setToolTipText("<html>Some sites answer any address with a page, so a crawl can keep inventing new ones for ever.<br>With this on, two kinds are skipped: addresses that repeat a folder over and over (/a/b/a/b/a/b),<br>and text from a site's crash report that only looks like a link (/app/file.js:68:18).<br>Real pages are not affected. Untick it only if a scan is missing pages it should find.</html>");
        JPanel p = Ui.vbox(avoidRow, avoidNote, skipLoops, Box.createVerticalStrut(6), checkRow, checkNote, optionsRow, Box.createVerticalStrut(6),
                Ui.bold("Extra headers on the scanner's requests"), Box.createVerticalStrut(3), extraRow);
        p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, Ui.GRID), Ui.pad(8, 0, 0, 0)));
        return p;
    }

    private void checkChanged() { showCheck(); }

    /**
     * Type the addresses this scan is not to request, one on a line. For pages
     * that have not been browsed to, and for whole areas given with a *.
     */
    private void addAvoid() {
        JTextArea typed = new JTextArea(5, 44);
        typed.setFont(Ui.PLAIN);
        // Typing goes straight into the box. The window puts OK in focus as it opens,
        // so the box is asked for once the window itself has the focus.
        typed.addHierarchyListener(e -> {
            if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) == 0 || !typed.isShowing()) return;
            java.awt.Window w = SwingUtilities.getWindowAncestor(typed);
            if (w == null) return;
            w.addWindowFocusListener(new java.awt.event.WindowAdapter() {
                @Override public void windowGainedFocus(java.awt.event.WindowEvent ev) {
                    w.removeWindowFocusListener(this);
                    SwingUtilities.invokeLater(typed::requestFocusInWindow);
                }
            });
        });
        JPanel p = new JPanel(new BorderLayout(0, 8));
        p.add(Ui.note("Type the addresses the scan must not request, one on a line. A whole address (https://app.example/logout), "
                + "a path that holds at every target (/logout), or * for anything (/admin/*). A page is left alone over http and https, on any port of its host."), BorderLayout.NORTH);
        p.add(Ui.scroll(typed), BorderLayout.CENTER);
        if (JOptionPane.showConfirmDialog(this, p, "Out of scope for this scan", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        for (String v : typedAddresses(typed.getText())) if (!avoid.contains(v)) { avoid.add(v); avoidModel.addElement(v); }
    }

    /** What was typed, a line at a time: blank lines and repeats dropped, spaces around an address removed. */
    static List<String> typedAddresses(String typed) {
        List<String> out = new ArrayList<>();
        if (typed == null) return out;
        for (String line : typed.split("\\R")) {
            String t = line.strip();
            if (!t.isEmpty() && !out.contains(t)) out.add(t);
        }
        return out;
    }

    /**
     * Pick the pages this scan is not to request, from the pages seen at its
     * targets. Pages whose names say they end a session are offered first and
     * already picked. The choice holds for this scan only; the suite's own
     * scope is not touched.
     */
    private void selectAvoid() {
        Set<String> sites = sites();
        java.util.TreeSet<String> pages = new java.util.TreeSet<>();
        List<LogEntry> all = ctx.store().all();
        for (int i = all.size() - 1, looked = 0; i >= 0 && looked < 20000; i--, looked++) {
            LogEntry e = all.get(i);
            try {
                if (e.service() == null || !sites.contains(e.service().url())) continue;
                String path = e.request().path();
                if (path != null && !path.isEmpty() && !path.equals("/")) pages.add(e.service().url() + path);
            } catch (RuntimeException ignored) { }
        }
        pages.removeAll(avoid);
        if (pages.isEmpty()) {
            JOptionPane.showMessageDialog(this, sites.isEmpty() ? "Enter the URLs to scan first."
                    : "No page of the target has been seen yet. Browse the application first, log out page included, then select again.",
                    "Out of scope for this scan", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        List<String> ordered = new ArrayList<>();
        java.util.regex.Pattern ends = java.util.regex.Pattern.compile("(?i)log[-_]?out|sign[-_]?out|log[-_]?off|sign[-_]?off");
        for (String pg : pages) if (ends.matcher(pg).find()) ordered.add(pg);
        int likely = ordered.size();
        for (String pg : pages) if (!ordered.contains(pg)) ordered.add(pg);
        JList<String> list = new JList<>(ordered.toArray(new String[0]));
        list.setFont(Ui.PLAIN);
        if (likely > 0) list.setSelectionInterval(0, likely - 1);
        JScrollPane sp = Ui.scroll(list);
        sp.setPreferredSize(new Dimension(Ui.em(560), Ui.em(280)));
        JPanel p = new JPanel(new BorderLayout(0, 8));
        p.add(Ui.note("A scan requests every page it finds. Select the pages it must not request: log out, and anything else that ends "
                + "your session or changes the account. Hold Ctrl to select several. A page is left alone over http and https, on any port of its host."), BorderLayout.NORTH);
        p.add(sp, BorderLayout.CENTER);
        if (JOptionPane.showConfirmDialog(this, p, "Out of scope for this scan", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        for (String v : list.getSelectedValuesList()) if (!avoid.contains(v)) { avoid.add(v); avoidModel.addElement(v); }
    }

    /** The session as the scan would send it now: the ticked headers. Empty when the scan logs in by itself. */
    private List<ScanAuth.Header> sessionNow() {
        return useBrowser.isSelected() ? ticked() : new ArrayList<>();
    }

    /** What a check was found to depend on, in words. */
    private String watches(ScanAuth.Check k) {
        if (!k.usable) return "";
        List<String> out = new ArrayList<>();
        for (String need : k.needs) {
            for (ScanAuth.Header h : sessionNow()) if (h.key().equals(need)) out.add(h.name());
        }
        return out.isEmpty() ? "" : String.join(", ", out);
    }

    private void showOptionsLabel() {
        String watch = !monitor ? "The session is not watched during the scan."
                : useCredentials.isSelected() && relogin ? "If the session ends, the scan logs in again."
                : pauseOnLoss ? "If the session ends, the scan pauses until there is a new one."
                : "If the session ends, the scan carries on and says so.";
        optionsLabel.setText(useNone.isSelected() ? " " : watch
                + (skipLogout.isSelected() ? " Links named log out or sign out are left alone." : ""));
    }

    private final List<String> formTokens = new ArrayList<>();

    /** Names typed with commas, spaces or new lines between them. */
    private static List<String> tokenList(String typed) {
        List<String> out = new ArrayList<>();
        for (String t : typed.split("[,\\s]+")) if (!t.isBlank() && !out.contains(t.strip())) out.add(t.strip());
        return out;
    }

    /** The window where each part of keeping the scan logged in is switched on or off. */
    private void showOptions() {
        JCheckBox watch = Ui.check("Watch the session while the scan runs", monitor);
        JRadioButton pause = Ui.radio("Pause the scan until there is a working session", pauseOnLoss);
        JRadioButton carryOn = Ui.radio("Carry on, and only tell me", !pauseOnLoss);
        ButtonGroup g = new ButtonGroup();
        g.add(pause); g.add(carryOn);
        JCheckBox each = Ui.check("Check each cookie and token separately, so one ending is not hidden by another", checkEach);
        JCheckBox again = Ui.check("Log in again when the session ends (username and password only)", relogin);
        JTextField in = Ui.field(inProof, 30), out = Ui.field(outProof, 30);
        JButton suggest = Ui.button("Suggest", "send the session check with and without the session, and offer text found only in one");
        JCheckBox logout = Ui.check("Leave log out links and buttons alone (addresses with log out, sign out, log off or sign off in them)", skipLogout.isSelected());
        JTextField tokens = Ui.field(String.join(", ", formTokens), 30);
        JButton tokenSuggest = Ui.button("Suggest", "list the hidden fields of forms seen at the target");
        tokenSuggest.addActionListener(e -> {
            List<String> found = ScanAuth.hiddenFields(ctx.store().all(), sites(), 12);
            if (found.isEmpty()) {
                JOptionPane.showMessageDialog(tokenSuggest, "No form with a hidden field of an unusual name has been seen at the target.\n"
                        + "Browse to the form first, then press Suggest again.", "Form tokens", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            JList<String> pick = new JList<>(found.toArray(new String[0]));
            pick.setFont(Ui.PLAIN);
            JPanel box = new JPanel(new BorderLayout(0, 6));
            box.add(Ui.note("Hidden fields of forms seen at the target. Pick the ones that change every time the form is opened."), BorderLayout.NORTH);
            box.add(Ui.scroll(pick), BorderLayout.CENTER);
            if (JOptionPane.showConfirmDialog(tokenSuggest, box, "Form tokens", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
            List<String> now = tokenList(tokens.getText());
            for (String v : pick.getSelectedValuesList()) if (!now.contains(v)) now.add(v);
            tokens.setText(String.join(", ", now));
        });
        Runnable enable = () -> {
            for (Component c : new Component[] {pause, carryOn, each, again, in, out, suggest}) c.setEnabled(watch.isSelected());
        };
        watch.addActionListener(e -> enable.run());
        enable.run();
        suggest.addActionListener(e -> suggestProof(suggest, in, out));
        for (JComponent c : new JComponent[] {watch, pause, carryOn, each, again, logout}) c.setOpaque(false);
        JPanel indent = Ui.vbox(Ui.label("When the session ends:"), pause, carryOn, Box.createVerticalStrut(4), each, again,
                Box.createVerticalStrut(4),
                Ui.note("Proof is optional. With none, a logged-out answer is one that looks like what the session check gives without the session."),
                Ui.form("A logged-in answer contains:", in, "A logged-out answer contains:", out), Ui.row(suggest));
        indent.setBorder(Ui.pad(0, 18, 0, 0));
        JPanel tokenRow = new JPanel(new BorderLayout(6, 0));
        tokenRow.setOpaque(false);
        tokenRow.add(tokens, BorderLayout.CENTER);
        tokenRow.add(tokenSuggest, BorderLayout.EAST);
        JPanel p = Ui.vbox(watch, indent, Box.createVerticalStrut(10), logout, Box.createVerticalStrut(10),
                Ui.bold("Form tokens"),
                Ui.note("A form that carries a fresh token every time it is opened is only tested if the scanner knows the token field's name. "
                        + "The usual names are known already. Add any other here, separated by commas."),
                tokenRow);
        if (JOptionPane.showConfirmDialog(this, p, "Session options", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        monitor = watch.isSelected();
        pauseOnLoss = pause.isSelected();
        checkEach = each.isSelected();
        relogin = again.isSelected();
        inProof = in.getText().strip();
        outProof = out.getText().strip();
        skipLogout.setSelected(logout.isSelected());
        formTokens.clear();
        formTokens.addAll(tokenList(tokens.getText()));
        showOptionsLabel();
        checkChanged();
    }

    /** Offer text that only a logged-in, or only a logged-out, answer to the session check has. */
    private void suggestProof(JButton button, JTextField in, JTextField out) {
        List<ScanAuth.Header> headers = new ArrayList<>(extra);
        if (useBrowser.isSelected()) headers.addAll(ticked());
        if (headers.isEmpty()) {
            JOptionPane.showMessageDialog(button, "There is no session to try with. With a username and password, the proof is looked for when the scan logs in.",
                    "Suggest", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        button.setEnabled(false);
        final ScanAuth.Check given = checks.isEmpty() ? null : checks.get(0);
        Set<String> sites = sites();
        List<LogEntry> history = ctx.store().all();
        new Thread(() -> {
            List<String> ins = new ArrayList<>(), outs = new ArrayList<>();
            try {
                List<ScanAuth.Check> from = given != null ? List.of(given) : ScanAuth.candidates(history, sites, 4);
                for (ScanAuth.Check c : from) {
                    String[] both = ScanAuth.bothAnswers(c, headers);
                    if (both == null) continue;
                    ins.addAll(ScanAuth.proofs(both[0], both[1], 6));
                    outs.addAll(ScanAuth.proofs(both[1], both[0], 6));
                    if (!ins.isEmpty() || !outs.isEmpty()) break;
                }
            } catch (RuntimeException ignored) { }
            SwingUtilities.invokeLater(() -> {
                button.setEnabled(true);
                if (ins.isEmpty() && outs.isEmpty()) {
                    JOptionPane.showMessageDialog(button, "No text was found that only one of the two answers has.", "Suggest", JOptionPane.INFORMATION_MESSAGE);
                    return;
                }
                JComboBox<String> a = new JComboBox<>(withNone(ins)), b = new JComboBox<>(withNone(outs));
                if (JOptionPane.showConfirmDialog(button, Ui.form("Only in the logged-in answer:", a, "Only in the logged-out answer:", b),
                        "Suggest", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
                if (a.getSelectedIndex() > 0) in.setText((String) a.getSelectedItem());
                if (b.getSelectedIndex() > 0) out.setText((String) b.getSelectedItem());
            });
        }, "session-proof").start();
    }

    private static String[] withNone(List<String> items) {
        List<String> all = new ArrayList<>(List.of("(none)"));
        all.addAll(items);
        return all.toArray(new String[0]);
    }

    private void showCheck() {
        String text;
        if (useNone.isSelected()) text = "Not used without a login.";
        else if (checks.isEmpty()) text = "None listed: they are found when the scan starts, from every host with a session. Press Find to see them now.";
        else {
            boolean tried = false;
            for (ScanAuth.Check c : checks) if (!c.measured.isEmpty()) tried = true;
            List<String> bare = new ArrayList<>();
            if (tried) for (ScanAuth.Header h : ScanAuth.unwatched(checks, sessionNow())) bare.add(h.name() + " on " + h.site());
            text = !tried ? "Press Test to try them on the application."
                    : bare.isEmpty() ? "Every session header is watched by a check."
                    : "Not watched: " + String.join("; ", bare) + ". Add a request that needs it, or its ending will not be noticed.";
        }
        checkNote.setText(text);
        checkNote.setToolTipText(text);
    }

    /** Pick requests from the browsing to use as session checks; each is tried on the application straight away. */
    private void addChecks(JButton test) {
        List<ScanAuth.Check> found = ScanAuth.candidates(ctx.store().all(), sites(), 200);
        if (found.isEmpty()) {
            JOptionPane.showMessageDialog(this, "The proxy history has no request yet that was sent with a session and answered 200.\n"
                    + "Open a page that needs the login in the browser, then add again.", "Session checks", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        DefaultListModel<String> m = new DefaultListModel<>();
        for (ScanAuth.Check c : found) m.addElement(c.request.method() + "  " + c.service.url() + c.request.requestTarget());
        JList<String> list = new JList<>(m);
        list.setFont(Ui.PLAIN);
        JScrollPane sp = Ui.scroll(list);
        sp.setPreferredSize(new Dimension(Ui.em(620), Ui.em(240)));
        JTextField text = Ui.field("", 30);
        JPanel p = new JPanel(new BorderLayout(0, 8));
        p.add(Ui.note("Pick requests that only work when you are logged in: an account page, an API call that returns your details. "
                + "Pick one for each host or part of the application; hold Ctrl to pick several. Each is tried with and without the session before it is used."), BorderLayout.NORTH);
        p.add(sp, BorderLayout.CENTER);
        p.add(Ui.form("A logged-in answer contains (optional):", text), BorderLayout.SOUTH);
        if (JOptionPane.showConfirmDialog(this, p, "Session checks", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        for (int i : list.getSelectedIndices()) {
            ScanAuth.Check c = found.get(i);
            c.text = text.getText().strip();
            c.length = -1;
            checks.add(c);
        }
        checkModel.fireTableDataChanged();
        showCheck();
        if (!sessionNow().isEmpty()) testChecks(test);
    }

    /** Send every listed check with and without the session and show what the application answered. */
    private void testChecks(JButton button) {
        List<ScanAuth.Header> session = sessionNow();
        if (useCredentials.isSelected()) { checkNote.setText("With a username and password, the checks are tried when the scan has logged in."); return; }
        if (session.isEmpty()) { checkNote.setText("There is no session to test with."); return; }
        if (checks.isEmpty()) { findChecks(button); return; }
        button.setEnabled(false);
        checkNote.setText("Testing...");
        List<ScanAuth.Check> all = new ArrayList<>(checks);
        List<ScanAuth.Header> typed = new ArrayList<>(extra);
        new Thread(() -> {
            for (ScanAuth.Check c : all) {
                try { ScanAuth.measure(c, session, typed); }
                catch (RuntimeException ex) { c.usable = false; c.measured = "could not be tried: " + ex; }
            }
            SwingUtilities.invokeLater(() -> { checkModel.fireTableDataChanged(); showCheck(); button.setEnabled(true); });
        }, "session-check-test").start();
    }

    /** Try requests from the browsing on every host with a session, and list the ones that tell logged in from logged out. */
    private void findChecks(JButton button) {
        List<ScanAuth.Header> session = sessionNow();
        if (useCredentials.isSelected()) { checkNote.setText("With a username and password, the checks are found when the scan has logged in."); return; }
        if (session.isEmpty()) { checkNote.setText("There is no session to test with."); return; }
        button.setEnabled(false);
        checkNote.setText("Trying requests from your browsing...");
        Set<String> sites = sites();
        List<LogEntry> history = ctx.store().all();
        List<ScanAuth.Header> typed = new ArrayList<>(extra);
        new Thread(() -> {
            List<ScanAuth.Check> got = new ArrayList<>();
            try { got = ScanAuth.choose(ScanAuth.candidatesAcross(history, sites, 6), session, typed, checkEach, inProof, outProof); }
            catch (RuntimeException ignored) { }
            final List<ScanAuth.Check> shown = got;
            SwingUtilities.invokeLater(() -> {
                button.setEnabled(true);
                if (shown.isEmpty()) {
                    checkNote.setText("No request in your browsing answered differently with and without the session. Add one by hand.");
                    return;
                }
                checks.clear();
                checks.addAll(shown);
                checkModel.fireTableDataChanged();
                showCheck();
            });
        }, "session-check-find").start();
    }

    private void addExtra() {
        JTextField name = Ui.field("", 18), value = Ui.field("", 34);
        JPanel form = Ui.form("Header:", name, "Value:", value);
        focusWhenShown(name);
        if (JOptionPane.showConfirmDialog(this, form, "Extra header", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        String n = name.getText().strip().replaceAll(":$", ""), v = value.getText().strip();
        if (n.isEmpty() || !n.matches("[!#$%&'*+.^_`|~0-9A-Za-z-]+")) {
            JOptionPane.showMessageDialog(this, "That is not a header name.", "Extra header", JOptionPane.WARNING_MESSAGE);
            return;
        }
        extra.add(new ScanAuth.Header("", n, v));
        extraModel.fireTableDataChanged();
    }

    // ---------------------------------------------------------------- result

    /** How the scan is to stay logged in, as set on this step. */
    public ScanAuth auth() {
        ScanAuth a = new ScanAuth();
        a.extra.addAll(extra);
        a.skipLogout = skipLogout.isSelected();
        a.skipLoops = skipLoops.isSelected();
        a.checks.addAll(checks);
        a.monitor = monitor; a.pauseOnLoss = pauseOnLoss; a.checkEach = checkEach; a.relogin = relogin;
        a.inProof = inProof; a.outProof = outProof;
        a.avoid.addAll(avoid);
        a.formTokens.addAll(formTokens);
        if (useBrowser.isSelected() && !ticked().isEmpty()) {
            a.mode = ScanAuth.Mode.BROWSER;
            a.headers.addAll(ticked());
            a.follow = follow.isSelected();
            for (Row r : rows) if (!r.use && r.cookie != null) a.dropCookies.add(r.header.site() + "\n" + r.cookie);
        } else if (useCredentials.isSelected() && selectedCredentials() != null) {
            LoginStore.Credentials c = selectedCredentials();
            a.mode = ScanAuth.Mode.CREDENTIALS;
            a.username = c.username;
            a.password = c.password;
            a.loginUrl = loginPage.getText().strip();
        }
        a.sessionMissing = useBrowser.isSelected() && a.mode == ScanAuth.Mode.NONE;
        if (a.mode == ScanAuth.Mode.NONE) a.checks.clear();
        return a;
    }

    public boolean usesCredentials() { return useCredentials.isSelected(); }
    public List<LoginStore.Credentials> credentials() { return new ArrayList<>(credentials); }

    /** A one-line description for the task card. */
    public String describe() { return auth().describe(); }

    /** Put the caret in a dialog's first field as it opens, so typing goes there. */
    private static void focusWhenShown(JComponent c) {
        c.addHierarchyListener(e -> {
            if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) != 0 && c.isShowing())
                SwingUtilities.invokeLater(c::requestFocusInWindow);
        });
    }

    private static JComponent link(String text, Runnable action) {
        JLabel l = new JLabel("<html><u>" + text + "</u></html>");
        l.setFont(Ui.PLAIN);
        l.setForeground(new Color(0x1A, 0x5F, 0xB4));
        l.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        l.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) { action.run(); }
        });
        return l;
    }

    private void selectFromLibrary() {
        String name = LibraryDialog.pick(this, "login", "Load from configuration library");
        if (name == null) return;
        Object o = LoginStore.load(name);
        if (o instanceof LoginStore.Credentials c) {
            credentials.add(c);
            credModel.fireTableDataChanged();
            credTable.setRowSelectionInterval(credentials.size() - 1, credentials.size() - 1);
        } else {
            JOptionPane.showMessageDialog(this, "That library entry is not a username and password.", "Load from configuration library", JOptionPane.INFORMATION_MESSAGE);
        }
    }

    private void saveToLibrary() {
        try {
            LoginStore.Credentials c = credTable.getSelectedRow() < 0 ? null : selectedCredentials();
            if (c == null) { JOptionPane.showMessageDialog(this, "Select a credential to save.", "Save to library", JOptionPane.INFORMATION_MESSAGE); return; }
            LoginStore.save(c);
        } catch (java.io.IOException e) {
            JOptionPane.showMessageDialog(this, "Could not save: " + e.getMessage(), "Save to library", JOptionPane.ERROR_MESSAGE);
        }
    }

    // ---- dialogs ----

    /** "New Login Credentials": label, username, password (with show/hide). */
    static final class CredentialsDialog {
        static LoginStore.Credentials show(Component parent, LoginStore.Credentials editing) {
            Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
            JDialog d = new JDialog(owner, editing == null ? "New Login Credentials" : "Edit Login Credentials", Dialog.ModalityType.APPLICATION_MODAL);
            LoginStore.Credentials[] out = {null};
            JTextField label = Ui.field(editing == null ? "" : editing.label);
            JTextField user = Ui.field(editing == null ? "" : editing.username);
            JPasswordField pass = Ui.passwordField(editing == null ? "" : editing.password);
            pass.setFont(Ui.PLAIN);
            JToggleButton eye = new JToggleButton(Glyphs.search(14, Theme.MUTED));
            eye.setToolTipText("show or hide the password");
            eye.setFocusable(false);
            char echo = pass.getEchoChar();
            eye.addActionListener(e -> pass.setEchoChar(eye.isSelected() ? (char) 0 : echo));
            JPanel form = Ui.form("Label:", label, "Username:", user, "Password:", Ui.row(pass, eye));
            form.setBorder(Ui.pad(16, 18, 8, 18));
            JButton ok = Ui.primaryButton("OK", "save these credentials");
            JButton cancel = Ui.button("Cancel");
            ok.addActionListener(e -> {
                if (label.getText().isBlank()) { JOptionPane.showMessageDialog(d, "Give the credentials a label.", "Login credentials", JOptionPane.WARNING_MESSAGE); return; }
                LoginStore.Credentials c = editing == null ? new LoginStore.Credentials() : editing;
                c.label = label.getText().strip(); c.username = user.getText(); c.password = new String(pass.getPassword());
                out[0] = c; d.dispose();
            });
            cancel.addActionListener(e -> d.dispose());
            JPanel bar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 8));
            bar.add(ok); bar.add(cancel);
            JPanel root = new JPanel(new BorderLayout());
            root.add(form, BorderLayout.CENTER); root.add(bar, BorderLayout.SOUTH);
            d.setContentPane(root); d.pack(); d.setLocationRelativeTo(parent); d.setVisible(true);
            return out[0];
        }
    }
}
