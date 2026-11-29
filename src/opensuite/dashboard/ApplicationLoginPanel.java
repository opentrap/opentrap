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
 * the session check (one request that only works when logged in), the option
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
        Row(ScanAuth.Header h) { header = h; }
    }
    private final List<Row> rows = new ArrayList<>();
    private final AbstractTableModel headerModel = new AbstractTableModel() {
        private final String[] cols = {"Send", "Site", "Header", "Value"};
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
                case 2 -> row.header.name();
                default -> row.header.value();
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
    private LoginFlow.Template loginTemplate;

    private final List<ScanAuth.Header> extra = new ArrayList<>();
    private final AbstractTableModel extraModel = new AbstractTableModel() {
        @Override public int getRowCount() { return extra.size(); }
        @Override public int getColumnCount() { return 2; }
        @Override public String getColumnName(int c) { return c == 0 ? "Header" : "Value"; }
        @Override public Object getValueAt(int r, int c) { return c == 0 ? extra.get(r).name() : extra.get(r).value(); }
    };
    private final JTable extraTable = new JTable(extraModel);

    private ScanAuth.Check check;
    private final JLabel checkLabel = Ui.label("");
    private final JLabel checkResult = Ui.label(" ");
    private final JCheckBox skipLogout = Ui.check("Leave log out links alone", true);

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
        skipLogout.setEnabled(session);
        showCheck();
    }

    // ------------------------------------------------------- browser session

    private JComponent browserCard() {
        Ui.styleTable(headerTable);
        headerTable.getColumnModel().getColumn(0).setMaxWidth(Ui.em(52));
        headerTable.getColumnModel().getColumn(1).setPreferredWidth(190);
        headerTable.getColumnModel().getColumn(2).setPreferredWidth(110);
        headerTable.getColumnModel().getColumn(3).setPreferredWidth(420);
        JButton refresh = Ui.button("Refresh", "read the proxy history again");
        refresh.addActionListener(e -> refresh());
        JPanel top = new JPanel(new BorderLayout(8, 0));
        top.setOpaque(false);
        top.add(headerNote, BorderLayout.CENTER);
        top.add(refresh, BorderLayout.EAST);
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
        for (Row r : rows) was.put(r.header.key(), r.use);
        rows.clear();
        for (ScanAuth.Header h : found) {
            Row r = new Row(h);
            r.use = was.getOrDefault(h.key(), Boolean.TRUE);
            rows.add(r);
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

    private List<ScanAuth.Header> ticked() {
        List<ScanAuth.Header> out = new ArrayList<>();
        for (Row r : rows) if (r.use) out.add(r.header);
        return out;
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
        p.add(Ui.note("The scan logs in with the selected credentials, and again by itself whenever the session ends. "
                + "It uses the login you made in the browser if there is one in the proxy history, or the login form it finds at the target."), BorderLayout.NORTH);
        p.add(mid, BorderLayout.CENTER);
        p.add(Ui.vbox(loginResult, links), BorderLayout.SOUTH);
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
        new Thread(() -> {
            String text;
            LoginFlow.Template t = null;
            try {
                t = LoginFlow.fromHistory(history, sites, c.username, c.password);
                if (t == null && first != null) t = LoginFlow.detect(first, "/");
                if (t == null) text = "No login was found: log in once in the browser so it is in the proxy history.";
                else {
                    LoginFlow.Result r = LoginFlow.login(t, c.username, c.password);
                    text = r.ok() ? "Logged in with " + t.describe() : "Not logged in: " + r.detail();
                }
            } catch (RuntimeException ex) {
                text = "Not logged in: " + ex;
            }
            final String shown = text;
            final LoginFlow.Template found = t;
            SwingUtilities.invokeLater(() -> { loginTemplate = found; loginResult.setText(shown); button.setEnabled(true); });
        }, "login-test").start();
    }

    // ------------------------------------------------- common to both modes

    private final List<Component> checkParts = new ArrayList<>();

    private JPanel commonPanel() {
        JButton choose = Ui.button("Choose...", "pick the request that shows the session is working");
        JButton test = Ui.button("Test", "send it with and without the session and compare");
        JButton clear = Ui.button("Automatic", "have a check worked out when the scan starts");
        choose.addActionListener(e -> chooseCheck());
        test.addActionListener(e -> testCheck(test));
        clear.addActionListener(e -> { check = null; checkChanged(); });
        checkParts.add(choose); checkParts.add(test); checkParts.add(clear); checkParts.add(checkLabel);
        JPanel checkRow = new JPanel(new BorderLayout(8, 0));
        checkRow.setOpaque(false);
        checkRow.add(Ui.bold("Session check:"), BorderLayout.WEST);
        checkRow.add(checkLabel, BorderLayout.CENTER);
        checkRow.add(Ui.row(choose, test, clear), BorderLayout.EAST);

        Ui.styleTable(extraTable);
        JButton add = Ui.button("Add"), remove = Ui.button("Remove");
        add.addActionListener(e -> addExtra());
        remove.addActionListener(e -> { int i = extraTable.getSelectedRow(); if (i >= 0) { extra.remove(i); extraModel.fireTableDataChanged(); } });
        JScrollPane sp = Ui.scroll(extraTable);
        sp.setPreferredSize(new Dimension(200, 62));
        JPanel extraRow = new JPanel(new BorderLayout(6, 0));
        extraRow.setOpaque(false);
        extraRow.add(Ui.buttonColumn(add, remove), BorderLayout.WEST);
        extraRow.add(sp, BorderLayout.CENTER);

        skipLogout.setOpaque(false);
        JPanel p = Ui.vbox(checkRow, checkResult, skipLogout, Box.createVerticalStrut(6),
                Ui.bold("Extra headers on the scanner's requests"), Box.createVerticalStrut(3), extraRow);
        p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, Ui.GRID), Ui.pad(8, 0, 0, 0)));
        return p;
    }

    private void checkChanged() { checkResult.setText(" "); showCheck(); }

    private void showCheck() {
        checkLabel.setText(useNone.isSelected() ? "not used without a login"
                : check == null ? "automatic: worked out when the scan starts" : check.label());
        checkLabel.setToolTipText(check == null ? null : check.label());
    }

    private void chooseCheck() {
        List<ScanAuth.Check> found = ScanAuth.candidates(ctx.store().all(), sites(), 60);
        if (found.isEmpty()) {
            JOptionPane.showMessageDialog(this, "The proxy history has no request yet that was sent with a session and answered 200.\n"
                    + "Open a page that needs the login in the browser, then choose again.", "Session check", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        DefaultListModel<String> m = new DefaultListModel<>();
        for (ScanAuth.Check c : found) m.addElement(c.request.method() + "  " + c.service.url() + c.request.requestTarget());
        JList<String> list = new JList<>(m);
        list.setFont(Ui.PLAIN);
        list.setSelectedIndex(0);
        JScrollPane sp = Ui.scroll(list);
        sp.setPreferredSize(new Dimension(Ui.em(620), Ui.em(240)));
        JTextField text = Ui.field("", 30);
        JPanel p = new JPanel(new BorderLayout(0, 8));
        p.add(Ui.note("Pick a request that only works when you are logged in: your account page, or an API call that returns your details."), BorderLayout.NORTH);
        p.add(sp, BorderLayout.CENTER);
        p.add(Ui.form("A logged-in answer contains (optional):", text), BorderLayout.SOUTH);
        if (JOptionPane.showConfirmDialog(this, p, "Session check", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        int i = list.getSelectedIndex();
        if (i < 0) return;
        check = found.get(i);
        check.text = text.getText().strip();
        check.length = -1;
        checkChanged();
    }

    private void testCheck(JButton button) {
        List<ScanAuth.Header> headers = new ArrayList<>(extra);
        if (useBrowser.isSelected()) headers.addAll(ticked());
        if (useCredentials.isSelected()) { checkResult.setText("With a login, the check is tried when the scan logs in."); return; }
        if (headers.isEmpty()) { checkResult.setText("There is no session to test with."); return; }
        button.setEnabled(false);
        checkResult.setText("Testing...");
        final ScanAuth.Check given = check;
        Set<String> sites = sites();
        List<LogEntry> history = ctx.store().all();
        new Thread(() -> {
            ScanAuth.Check use = given;
            String text;
            try {
                if (use != null) text = ScanAuth.distinguishes(use, headers);
                else {
                    text = "No request in the proxy history tells logged in from logged out. Choose one.";
                    for (ScanAuth.Check c : ScanAuth.candidates(history, sites, 6)) {
                        String r = ScanAuth.distinguishes(c, headers);
                        if (r.startsWith("Good")) { use = c; text = r; break; }
                    }
                }
            } catch (RuntimeException ex) {
                text = "Failed: " + ex;
            }
            final ScanAuth.Check chosen = use;
            final String shown = text;
            SwingUtilities.invokeLater(() -> { check = chosen; showCheck(); checkResult.setText(shown); button.setEnabled(true); });
        }, "session-check-test").start();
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
        a.check = check;
        if (useBrowser.isSelected() && !ticked().isEmpty()) {
            a.mode = ScanAuth.Mode.BROWSER;
            a.headers.addAll(ticked());
            a.follow = follow.isSelected();
        } else if (useCredentials.isSelected() && selectedCredentials() != null) {
            LoginStore.Credentials c = selectedCredentials();
            a.mode = ScanAuth.Mode.CREDENTIALS;
            a.username = c.username;
            a.password = c.password;
            a.login = loginTemplate;
        }
        if (a.mode == ScanAuth.Mode.NONE) a.check = null;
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
