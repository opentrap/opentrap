package opentrap.ui.settings;

import opentrap.core.Settings;
import opentrap.core.SuiteContext;
import opentrap.ui.Glyphs;
import opentrap.ui.OptionsPage;
import opentrap.ui.Theme;
import opentrap.ui.Ui;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/** Settings > User interface pages: Side panel, Message editor, Hotkeys, Display. */
public final class InterfacePages {
    private InterfacePages() {}

    public static final String[] INSPECTOR_WIDGETS = {"Selection", "Request attributes", "Request query parameters",
            "Request body parameters", "Request cookies", "Request headers", "Response headers"};

    /** The settings key of one Inspector widget's Show, Open by default or Wrap text. */
    public static String inspectorKey(String widget, String what) {
        return "inspector." + widget.toLowerCase().replace(' ', '-') + "." + what;
    }

    /** A stored order of names, with any the store does not know appended and any it should not know dropped. */
    public static List<String> ordered(Settings s, String key, String[] all) {
        List<String> out = new ArrayList<>();
        for (String n : s.get(key, "").split("\\|")) if (List.of(all).contains(n) && !out.contains(n)) out.add(n);
        for (String n : all) if (!out.contains(n)) out.add(n);
        return out;
    }

    public static SettingsPage sidePanel(SuiteContext ctx) {
        Settings s = ctx.settings();
        SettingsPage p = new SettingsPage();
        JRadioButton[] pos = SettingsPage.radios(s, "sidepanel.position", "right", new String[]{"left", "right"}, "Left", "Right");
        JRadioButton[] mode = SettingsPage.radios(s, "sidepanel.mode", "auto", new String[]{"auto", "collapsed"},
                "Auto-expanded when there is enough space", "Always collapsed");
        JPanel layout = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        layout.setOpaque(false);
        layout.add(SettingsPage.radioGroup("Position", pos));
        layout.add(SettingsPage.groupRule());
        layout.add(SettingsPage.radioGroup("Display mode", mode));
        p.block("Default side panel layout", SettingsPage.Kind.USER,
                "Use these settings to choose the default layout for side panels in all tools except Intruder.",
                () -> { s.remove("sidepanel.position"); s.remove("sidepanel.mode"); pos[1].setSelected(true); mode[0].setSelected(true); },
                layout);

        List<String> names = ordered(s, "inspector.order", INSPECTOR_WIDGETS);
        String[] what = { "show", "open", "wrap" };
        CheckTable table = new CheckTable(new CheckTable.Rows() {
            @Override public int count() { return names.size(); }
            @Override public String name(int r) { return names.get(r); }
            // The selection widget is always there, open, and wrapped: it shows what is selected.
            @Override public boolean locked(int r) { return "Selection".equals(names.get(r)); }
            @Override public boolean get(int r, int c) { return locked(r) || s.getBool(inspectorKey(names.get(r), what[c]), c == 0); }
            @Override public void set(int r, int c, boolean v) { s.setBool(inspectorKey(names.get(r), what[c]), v); }
            @Override public void move(int from, int to) {
                names.add(to, names.remove(from));
                s.set("inspector.order", String.join("|", names));
            }
        }, "Widget", new String[] { "Show", "Open by default", "Wrap text" }, 83, 205, 120, 179, 150);
        p.block("Inspector widgets", SettingsPage.Kind.USER,
                "Use these settings to adjust how widgets are displayed in the inspector.",
                () -> { SettingsPage.clearPrefix(s, "inspector."); names.clear(); names.addAll(List.of(INSPECTOR_WIDGETS)); table.repaint(); },
                table);
        return p;
    }

    public static final String[] REQUEST_VIEWS = {"Pretty", "Raw", "Hex", "Headers", "Query params", "Body params", "Cookies", "Attributes"};
    public static final String[] RESPONSE_VIEWS = {"Pretty", "Raw", "Hex", "Render", "Headers"};

    /** The settings key of one editor view's Show or Wrap text; the prefix is editor.request. or editor.response. */
    public static String viewKey(String prefix, String view, String what) {
        return prefix + view.toLowerCase().replace(' ', '-') + "." + what;
    }

    /** Whether a view is on offer unless set otherwise: the text and rendered views are, the tables are not. */
    public static boolean viewShownByDefault(String view) {
        return List.of("Pretty", "Raw", "Hex", "Render").contains(view);
    }

    private static CheckTable viewsTable(Settings s, String prefix, String[] views, Runnable[] reset) {
        List<String> names = ordered(s, prefix + "order", views);
        String[] what = { "show", "wrap" };
        CheckTable table = new CheckTable(new CheckTable.Rows() {
            @Override public int count() { return names.size(); }
            @Override public String name(int r) { return names.get(r); }
            // The text views wrap or not from their own toolbar; only the table views have the setting.
            @Override public boolean has(int r, int c) { return c == 0 || !viewShownByDefault(names.get(r)); }
            // Raw is always on offer: it is the message as it is.
            @Override public boolean fixed(int r, int c) { return c == 0 && "Raw".equals(names.get(r)); }
            @Override public boolean get(int r, int c) {
                if (fixed(r, c)) return true;
                return s.getBool(viewKey(prefix, names.get(r), what[c]), c == 0 && viewShownByDefault(names.get(r)));
            }
            @Override public void set(int r, int c, boolean v) { s.setBool(viewKey(prefix, names.get(r), what[c]), v); }
            @Override public void move(int from, int to) {
                names.add(to, names.remove(from));
                s.set(prefix + "order", String.join("|", names));
            }
        }, "Type", new String[] { "Show", "Wrap text" }, 0, 242, 244, 241);
        reset[0] = () -> { SettingsPage.clearPrefix(s, prefix); names.clear(); names.addAll(List.of(views)); table.repaint(); };
        return table;
    }

    public static SettingsPage messageEditor(SuiteContext ctx) {
        Settings s = ctx.settings();
        SettingsPage p = new SettingsPage();
        Runnable[] resetRequest = new Runnable[1], resetResponse = new Runnable[1];
        CheckTable requestViews = viewsTable(s, "editor.request.", REQUEST_VIEWS, resetRequest);
        CheckTable responseViews = viewsTable(s, "editor.response.", RESPONSE_VIEWS, resetResponse);
        p.block("Message editor request views", SettingsPage.Kind.USER,
                "Use these settings to adjust which views are available from the toolbar above each request and in which order they appear.",
                () -> resetRequest[0].run(), requestViews);
        p.block("Message editor response views", SettingsPage.Kind.USER,
                "Use these settings to adjust which views are available from the toolbar above each response and in which order they appear.",
                () -> resetResponse[0].run(), responseViews);
        JTextField font = Ui.field(s.get("editor.font", "Monospaced " + Theme.FONT_SIZE + "pt"));
        font.setEditable(false);
        font.setFocusable(false);
        font.setHorizontalAlignment(SwingConstants.CENTER);
        font.setPreferredSize(new Dimension(314, 22));
        JPanel fontRow = new JPanel();
        fontRow.setLayout(new BoxLayout(fontRow, BoxLayout.X_AXIS));
        fontRow.setOpaque(false);
        JButton change = Ui.button("Change font ...");
        change.addActionListener(e -> {
            String[] families = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
            JComboBox<String> fam = Ui.combo(families);
            fam.setSelectedItem(s.get("editor.font", "Monospaced " + Theme.FONT_SIZE + "pt").replaceAll(" \\d+pt$", ""));
            JSpinner size = new JSpinner(new SpinnerNumberModel(Theme.FONT_SIZE, 6, 40, 1));
            JPanel f = Ui.form("Family:", fam, "Size:", size);
            f.setBorder(Ui.pad(10, 10, 10, 10));
            if (JOptionPane.showConfirmDialog(change, f, "Message editor font", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
                String v = fam.getSelectedItem() + " " + size.getValue() + "pt";
                s.set("editor.font", v); font.setText(v);
            }
        });
        JLabel fontLabel = opentrap.ui.Sections.caption("Font:");
        for (Component c : new Component[] { fontLabel, Box.createHorizontalStrut(5), font, Box.createHorizontalStrut(5), change }) fontRow.add(c);
        fontRow.setPreferredSize(new Dimension(fontLabel.getPreferredSize().width + 10 + 314 + change.getPreferredSize().width, 22));
        p.block("HTTP message display", SettingsPage.Kind.USER,
                "Use these settings to control how HTTP messages are displayed.",
                () -> SettingsPage.clearPrefix(s, "editor.display."),
                fontRow, opentrap.ui.Sections.gap(10),
                SettingsPage.check(s, "editor.display.highlightRequest", true, "Highlight request syntax"),
                SettingsPage.check(s, "editor.display.highlightResponse", true, "Highlight response syntax"),
                SettingsPage.check(s, "editor.display.prettyByDefault", true, "Pretty print by default"),
                SettingsPage.check(s, "editor.display.hideDecodedOnHover", false, "Hide decoded text on hover"));
        JRadioButton[] cs = SettingsPage.radios(s, "editor.charset", "auto", new String[]{"auto", "platform", "raw", "specific"},
                "Recognize automatically based on message headers", "Use the platform default (UTF-8)", "Display as raw bytes", "Use a specific character set:");
        JComboBox<String> charset = SettingsPage.combo(s, "editor.charset.name", java.nio.charset.Charset.availableCharsets().keySet().toArray(new String[0]), "UTF-8");
        p.block("Character sets", SettingsPage.Kind.USER,
                "Which character set is used to display message bodies.",
                () -> { s.set("editor.charset", "auto"); s.set("editor.charset.name", "UTF-8"); },
                cs[0], cs[1], cs[2], Ui.row(cs[3], charset));
        p.block("HTML rendering", SettingsPage.Kind.USER,
                "Whether the Render view may fetch the images, styles and scripts a page refers to.",
                () -> s.setBool("render.allowHttp", false),
                SettingsPage.check(s, "render.allowHttp", false, "Make additional HTTP requests if required to render the page"));
        p.block("HTTP message search", SettingsPage.Kind.USER,
                "Defaults for the search box at the bottom of every message editor.",
                () -> SettingsPage.clearPrefix(s, "editor.search."),
                Ui.row(SettingsPage.check(s, "editor.search.caseSensitive", false, "Case sensitive"),
                       SettingsPage.check(s, "editor.search.regex", false, "Regex"),
                       SettingsPage.check(s, "editor.search.autoScroll", false, "Auto-scroll to match when text changes")));
        p.block("Hide request headers", SettingsPage.Kind.USER,
                "Headers the Pretty view folds away by default, so the interesting part of a request is visible at once.",
                () -> { s.setBool("editor.hideRequestHeaders", false); s.set("editor.hideRequestHeaders.list", ""); },
                SettingsPage.check(s, "editor.hideRequestHeaders", false, "Hide the following headers by default:"),
                new ListBox(s, "editor.hideRequestHeaders.list", List.of("accept", "accept-encoding", "accept-language", "if-modified-since", "if-none-match",
                        "priority", "sec-ch-ua", "sec-ch-ua-mobile", "sec-ch-ua-platform", "sec-fetch-dest", "sec-fetch-mode", "sec-fetch-site", "sec-fetch-user", "upgrade-insecure-requests"), "Enter a new header"));
        p.block("Hide response headers", SettingsPage.Kind.USER,
                "Headers the Pretty view folds away by default in responses.",
                () -> { s.setBool("editor.hideResponseHeaders", false); s.set("editor.hideResponseHeaders.list", ""); },
                SettingsPage.check(s, "editor.hideResponseHeaders", false, "Hide the following headers by default:"),
                new ListBox(s, "editor.hideResponseHeaders.list", List.of("accept-ranges", "alt-svc", "cache-control", "cf-ray", "connection", "content-security-policy",
                        "cross-origin-embedder-policy", "cross-origin-opener-policy", "cross-origin-resource-policy", "date", "etag", "expires", "last-modified", "nel",
                        "report-to", "server", "strict-transport-security", "vary", "via", "x-content-type-options", "x-frame-options", "x-xss-protection"), "Enter a new header"));
        return p;
    }

    /** A list with Remove / Clear and an Add field, persisted as newline-separated text. */
    static final class ListBox extends JPanel {
        ListBox(Settings s, String key, List<String> defaults, String placeholder) {
            super(new BorderLayout(8, 0));
            setOpaque(false);
            DefaultListModel<String> m = new DefaultListModel<>();
            String cur = s.get(key, "");
            for (String v : cur.isEmpty() ? defaults : List.of(cur.split("\n"))) if (!v.isBlank()) m.addElement(v);
            Runnable save = () -> { StringBuilder sb = new StringBuilder(); for (int i = 0; i < m.size(); i++) sb.append(m.get(i)).append('\n'); s.set(key, sb.toString()); };
            JList<String> list = new JList<>(m);
            list.setFont(Ui.PLAIN);
            JButton remove = Ui.button("Remove"), clear = Ui.button("Clear");
            remove.addActionListener(e -> { int i = list.getSelectedIndex(); if (i >= 0) { m.remove(i); save.run(); } });
            clear.addActionListener(e -> { m.clear(); save.run(); });
            JTextField entry = Ui.field("");
            entry.putClientProperty("JTextField.placeholderText", placeholder);
            JButton add = Ui.button("Add");
            add.addActionListener(e -> { if (!entry.getText().isBlank()) { m.addElement(entry.getText().strip()); entry.setText(""); save.run(); } });
            entry.addActionListener(e -> add.doClick());
            JScrollPane sp = Ui.scroll(list);
            sp.setPreferredSize(new Dimension(420, 120));
            add(Ui.buttonColumn(remove, clear), BorderLayout.WEST);
            add(sp, BorderLayout.CENTER);
            add(Ui.row(add, entry), BorderLayout.SOUTH);
        }
    }

    public static SettingsPage hotkeys(SuiteContext ctx) {
        Settings s = ctx.settings();
        SettingsPage p = new SettingsPage();
        JTextField search = Ui.field("");
        search.putClientProperty("JTextField.placeholderText", "Search");
        HotkeyTable table = new HotkeyTable(s);
        search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { table.filter(search.getText()); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { table.filter(search.getText()); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { table.filter(search.getText()); }
        });
        p.block("Hotkeys", SettingsPage.Kind.USER,
                "Select an action to change its hotkey. All hotkeys must use the Control key together with another key; "
              + "use the reset mark beside a row to return it to its default.",
                () -> SettingsPage.clearPrefix(s, "hotkey."),
                search, table);
        return p;
    }

    /** Action / Category / Hotkey. Rows are the suite's bindable actions; the reference list is appended as it is confirmed. */
    static final class HotkeyTable extends JPanel {
        record Action(String name, String category, String def) {}
        static final List<Action> ACTIONS = List.of(
                new Action("Active scan selected message", "Scan", ""),
                new Action("Add notes", "Annotate", ""),
                new Action("Add payload position", "Payload positions", ""),
                new Action("Add to existing issue", "Record an issue", ""),
                new Action("Add to scope", "Scope", ""),
                new Action("Add to site map", "Site map", ""),
                new Action("Analyze target", "Engagement tools", ""),
                new Action("Audit again", "Audit", ""),
                new Action("Backspace word", "Edit", "Ctrl+Backspace"),
                new Action("Base64 URL-decode", "Edit", ""),
                new Action("Base64 URL-encode", "Edit", ""),
                new Action("Base64-decode", "Edit", "Ctrl+Shift+B"),
                new Action("Base64-encode", "Edit", "Ctrl+B"),
                new Action("Cancel", "Audit queue management", ""),
                new Action("Certain", "Issue rating", ""),
                new Action("Change method", "Edit", ""),
                new Action("Change request method", "Edit", ""),
                new Action("Clear highlight", "Annotate", ""),
                new Action("Clear history", "History", ""),
                new Action("Clear interaction history", "Collaborator", ""),
                new Action("Clear log", "History", ""),
                new Action("Clear payload positions", "Payload positions", ""),
                new Action("Close all tabs", "Close", ""),
                new Action("Close all tabs in group", "Group management", ""),
                new Action("Close other tabs", "Close", ""),
                new Action("Close other tabs in group", "Group", ""),
                new Action("Close tab", "Tab", ""),
                new Action("Close tabs the right", "Close", ""),
                new Action("Close tabs to the left", "Close", ""),
                new Action("Close tabs to the right", "Close", ""),
                new Action("Collapse branch", "Branch", ""),
                new Action("Compare site maps", "Site map", ""),
                new Action("Copy", "Edit", "Ctrl+C"),
                new Action("Copy as curl command (bash)", "Export", ""),
                new Action("Copy collection link", "Manage collection", ""),
                new Action("Copy links in", "Export", ""),
                new Action("Copy name", "Edit", ""),
                new Action("Copy prettified", "Edit", "Ctrl+Alt+C"),
                new Action("Copy to new collection", "Collections", ""),
                new Action("Cut", "Edit", "Ctrl+X"),
                new Action("Define extract grep from response", "Attack results", ""),
                new Action("Delete", "Delete custom action", ""),
                new Action("Delete collection", "Delete collection", ""),
                new Action("Delete custom scan checks", "Custom scan checks", ""),
                new Action("Delete issues", "Issue", ""),
                new Action("Delete item", "Edit", ""),
                new Action("Delete line", "Edit", "Ctrl+D"),
                new Action("Delete selected interactions", "Collaborator", ""),
                new Action("Delete word", "Edit", "Ctrl+Delete"),
                new Action("Detach tab", "Tab management", ""),
                new Action("Discover content", "Engagement tools", ""),
                new Action("Done", "Annotate", ""),
                new Action("Drop", "Intercept", ""),
                new Action("Drop all intercepted messages", "Intercept", ""),
                new Action("Drop intercepted message", "Intercept", ""),
                new Action("Duplicate collection", "Manage collection", ""),
                new Action("Duplicate custom scan checks", "Custom scan checks", ""),
                new Action("Duplicate tab", "Tab", ""),
                new Action("Edit", "Custom action", ""),
                new Action("Edit and resend", "WebSocket", ""),
                new Action("Edit custom scan check", "Custom scan checks", ""),
                new Action("Edit group", "Group", ""),
                new Action("Expand branch", "Branch", ""),
                new Action("Expand requested items", "Branch", ""),
                new Action("Explain selected text", "Al", "Ctrl+E"),
                new Action("Explore issue", "Al", ""),
                new Action("Export as EML", "Export", ""),
                new Action("Export CSV", "Export", ""),
                new Action("False positive", "Issue rating", ""),
                new Action("Find comments", "Engagement tools", ""),
                new Action("Find references", "Engagement tools", ""),
                new Action("Find scripts", "Engagement tools", ""),
                new Action("Firm", "Issue rating", ""),
                new Action("For this directory", "Don't intercept requests", ""),
                new Action("For this file extension", "Don't intercept requests", ""),
                new Action("Form URL-encoded", "Edit", ""),
                new Action("Format BCheck", "Edit", ""),
                new Action("Forward", "Intercept", ""),
                new Action("Forward all intercepted messages", "Intercept", ""),
                new Action("Forward intercepted", "Intercept", "Ctrl+F"),
                new Action("Forward intercepted message", "Intercept", "Ctrl+F"),
                new Action("Forward intercepted request and intercept the response", "Intercept", ""),
                new Action("From this host", "Don't intercept", ""),
                new Action("From this IP address", "Don't intercept responses", ""),
                new Action("Ga ta Ganiiancar", "Quritch tah", ""),
                new Action("Generate CSRF PoC", "Engagement tools", ""),
                new Action("Go back in tab history", "Table navigation", ""),
                new Action("Go forward in tab history", "Table navigation", ""),
                new Action("Go paragraph", "Edit", "Ctrl+Down"),
                new Action("Go previous paragraph (with selection)", "Edit", "Ctrl+Shift+Up"),
                new Action("Go Proxy Match and replace", "Switch tab", ""),
                new Action("Go to Extensions > Bambaa library", "SWITcn Tad", ""),
                new Action("Go to Extensions > BApp Store", "Switch tab", ""),
                new Action("Go to Extensions > Custom checks", "Switch tab", ""),
                new Action("Go to Extensions > Installed", "Switch tab", ""),
                new Action("Go to Intruder", "Switch tab", "Ctrl+Shift+1"),
                new Action("Go to item in site map", "Go to source", ""),
                new Action("Go to Logger", "Switch tab", "Ctrl+Shift+L"),
                new Action("Go to next paragraph", "Edit", "Ctrl+Down"),
                new Action("Go to next paragraph (with text selection)", "Edit", "Ctrl+ShifttDown"),
                new Action("Go to next tab", "Tab", "Ctrl+Equals"),
                new Action("Go to next word", "Edit", "Ctrl+Right"),
                new Action("Go to next word (with text selection)", "Edit", "Ctrl+Shift+Right"),
                new Action("Go to Organizer", "Switch tab", "Ctrl+Shift+O"),
                new Action("Go to previous paragraph", "Edit", "Ctrl+Up"),
                new Action("Go to previous tab", "Tab", "Ctrl+Minus"),
                new Action("Go to previous word", "Edit", "Ctrl+Left"),
                new Action("Go to previous word (with text selection)", "Edit", "Ctrl+Shift+Left"),
                new Action("Go to Proxy", "Switch tab", "Ctrl+Shift+P"),
                new Action("Go to Proxy > HTTP history", "Switch tab", ""),
                new Action("Go to Proxy > Intercept", "Switch tab", ""),
                new Action("Go to Proxy > WebSockets history", "Switch tab", ""),
                new Action("Go to Repeater", "Switch tab", "Ctrl+Shift+R"),
                new Action("Go to Repeater tab", "Go to source", ""),
                new Action("K ea 2 ee", "Edit —", "Ctrl+X"),
                new Action("Mark as read", "Collaborator", ""),
                new Action("Medium", "Issue rating", ""),
                new Action("Move to new collection", "Collections", ""),
                new Action("Multipart", "Edit", ""),
                new Action("New Collaborator tab", "Create", ""),
                new Action("New group", "Move to group", ""),
                new Action("New HTTP tab", "Create", ""),
                new Action("New Intruder tab", "Create", ""),
                new Action("New tab group", "Add tab to group", ""),
                new Action("New WebSocket tab", "Create", ""),
                new Action("Next search result in editor", "Edit", "Ctrl+Period"),
                new Action("Open All issues panel", "Open", ""),
                new Action("Open command palette", "Open", "Ctrl+K"),
                new Action("Open Event", "Open", ""),
                new Action("Open new scan launcher", "Scan", ""),
                new Action("Open response in browser", "Open in browser", ""),
                new Action("Open search window", "Open", ""),
                new Action("Open settings window", "Open", ""),
                new Action("Passive scan selected message", "Scan", ""),
                new Action("Paste", "Fdit", "Ctrl+V"),
                new Action("Previous search result in editor", "Edit", "Ctrl+Comma"),
                new Action("Redo", "Edit", "Ctrl+Y"),
                new Action("Schedule task", "Engagement tools", ""),
                new Action("Scrolling view", "Tab view settings", ""),
                new Action("Search", "tools", ""),
                new Action("Search in editor", "Edit", "Ctrl+S"),
                new Action("Search tab names", "Tab", ""),
                new Action("Select all", "Edit", "Ctrl+A"),
                new Action("Select response view", "Edit", ""),
                new Action("Send", "Send", ""),
                new Action("Send Organizer", "Send", "Ctrl+O"),
                new Action("Send Repeater request", "Repeater", "Ctrl+Space"),
                new Action("Send response to Comparer", "Send to", ""),
                new Action("Send to Comparer", "Send to", ""),
                new Action("Send to Custom scan checks editor", "Send to", ""),
                new Action("Send to Decoder", "Send to", ""),
                new Action("Send to Intruder", "Send to", "Ctrl+I"),
                new Action("Send to Organizer", "Send to", "Ctrl+O"),
                new Action("Send to Repeater", "Send to", "Ctrl+R"),
                new Action("Send to Sequencer", "Send to", ""),
                new Action("Set introspection query", "API definitions", ""),
                new Action("Set legacy introspection query", "API definitions", ""),
                new Action("Share collection", "Manage collection", ""),
                new Action("Show details in new window", "Audit queue", ""),
                new Action("Show insertion points", "Audit", ""),
                new Action("Show new history window", "Window", ""),
                new Action("To this IP address", "Don't Teaneaa a", ""),
                new Action("Toggle between last-used body encodings", "Edit", ""),
                new Action("Toggle confidence", "Issue rating", ""),
                new Action("Toggle display non-printable characters", "Edit", ""),
                new Action("Toggle hide uninteresting headers", "Edit", ""),
                new Action("Toggle interception on/off", "Intercept", "Ctrl+T"),
                new Action("Toggle line wrapping", "Edit", ""),
                new Action("Toggle live URL-encoding", "Edit", ""),
                new Action("Toggle prettify", "Edit", ""),
                new Action("Toggle severity", "Issue rating", ""),
                new Action("Toggle side panel", "Open", ""),
                new Action("Toggle tab view", "Tab view settings", ""),
                new Action("Toggle task execution", "Scan", ""),
                new Action("Undo", "Edit", "Ctrl+Z"),
                new Action("Ungroup tabs", "Group management", ""),
                new Action("URL-decode", "Edit", "Ctrl+Shift+U"),
                new Action("URL-encode all characters", "Edit", ""),
                new Action("URL-encode all characters (Unicode)", "Edit", ""),
                new Action("URL-encode key characters", "Edit", "Ctrl+U"),
                new Action("URL-encode key characters (Unicode)", "Edit", ""),
                new Action("Verified", "Issue rating", ""),
                new Action("With this content type", "Don't intercept responses", ""),
                new Action("With this response code", "Don't intercept responses", ""),
                new Action("Wrapped view", "Tab view settings", ""),
                new Action("Z Export custom checks", "Custom checks", ""));
        private final Settings s;
        private final List<Action> shown = new ArrayList<>(ACTIONS);
        private final AbstractTableModel model = new AbstractTableModel() {
            @Override public int getRowCount() { return shown.size(); }
            @Override public int getColumnCount() { return 3; }
            @Override public String getColumnName(int c) { return c == 0 ? "Action" : c == 1 ? "Category" : "Hotkey"; }
            @Override public Object getValueAt(int r, int c) {
                Action a = shown.get(r);
                return c == 0 ? a.name() : c == 1 ? a.category() : s.get("hotkey." + a.name(), a.def());
            }
        };
        HotkeyTable(Settings s) {
            super(new BorderLayout());
            this.s = s;
            setOpaque(false);
            JTable t = new JTable(model);
            Ui.styleTable(t);
            Ui.distributeWidths(t, 300, 150, 140);
            t.addMouseListener(new java.awt.event.MouseAdapter() {
                @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                    int r = t.getSelectedRow();
                    if (e.getClickCount() == 2 && r >= 0) edit(shown.get(r));
                }
            });
            JScrollPane sp = Ui.scroll(t);
            sp.setPreferredSize(new Dimension(600, 320));
            add(sp, BorderLayout.CENTER);
        }
        void filter(String q) {
            shown.clear();
            String n = q.strip().toLowerCase();
            for (Action a : ACTIONS) if (n.isEmpty() || a.name().toLowerCase().contains(n) || a.category().toLowerCase().contains(n)) shown.add(a);
            model.fireTableDataChanged();
        }
        private void edit(Action a) {
            JTextField f = Ui.field(s.get("hotkey." + a.name(), a.def()));
            f.setEditable(false);
            f.addKeyListener(new java.awt.event.KeyAdapter() {
                @Override public void keyPressed(java.awt.event.KeyEvent e) {
                    if (e.getKeyCode() == java.awt.event.KeyEvent.VK_CONTROL || e.getKeyCode() == java.awt.event.KeyEvent.VK_SHIFT || e.getKeyCode() == java.awt.event.KeyEvent.VK_ALT) return;
                    if (!e.isControlDown()) { f.setText("Hotkeys must use Ctrl"); return; }
                    f.setText("Ctrl+" + (e.isShiftDown() ? "Shift+" : "") + (e.isAltDown() ? "Alt+" : "") + java.awt.event.KeyEvent.getKeyText(e.getKeyCode()));
                }
            });
            JButton reset = Ui.button("Reset to default");
            reset.addActionListener(e -> f.setText(a.def()));
            JPanel form = Ui.vbox(Ui.label("Press the new hotkey for \"" + a.name() + "\":"), Ui.row(f, reset));
            form.setBorder(Ui.pad(10, 10, 10, 10));
            if (JOptionPane.showConfirmDialog(this, form, "Hotkey", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION
                    && f.getText().startsWith("Ctrl")) {
                s.set("hotkey." + a.name(), f.getText());
                model.fireTableDataChanged();
            }
        }
    }

    public static SettingsPage display(SuiteContext ctx, JComponent existingDisplay) {
        Settings s = ctx.settings();
        SettingsPage p = new SettingsPage();
        JComboBox<String> fontSize = SettingsPage.combo(s, "ui.fontSize", new String[]{"10", "11", "12", "13", "14", "15", "16", "18", "20"}, String.valueOf(Theme.DEFAULT_FONT_SIZE));
        JRadioButton light = Ui.radio("Light", !Theme.darkPreferred());
        JRadioButton dark = Ui.radio("Dark", Theme.darkPreferred());
        ButtonGroup g = new ButtonGroup(); g.add(light); g.add(dark);
        java.awt.event.ItemListener theme = e -> {
            boolean wantDark = dark.isSelected();
            if (wantDark == Theme.dark) return;
            s.set("ui.theme", wantDark ? "dark" : "light");
            try { java.util.prefs.Preferences.userRoot().node("opentrap.v1").put("ui.theme", wantDark ? "dark" : "light"); } catch (Exception ignore) { }
            if (opentrap.ui.UiScale.relaunchWith(opentrap.ui.UiScale.desired(), opentrap.ui.Main.launchArgs)) System.exit(0);
        };
        light.addItemListener(theme); dark.addItemListener(theme);
        p.block("Appearance", SettingsPage.Kind.USER,
                "The interface font size and colour theme. Changing the theme restarts the app so every panel comes up consistent.",
                () -> { s.set("ui.fontSize", String.valueOf(Theme.DEFAULT_FONT_SIZE)); },
                SettingsPage.labelled("Font size:", fontSize),
                SettingsPage.labelled("Theme:", light, dark));
        if (existingDisplay != null) p.addSection(existingDisplay);
        JCheckBox configure = SettingsPage.check(s, "ui.scale.configure", true, "Configure scaling settings");
        JCheckBox systemDpi = SettingsPage.check(s, "ui.scale.systemDpi", true, "Use system DPI settings");
        JComboBox<String> factor = SettingsPage.combo(s, "ui.scale.factor", new String[]{"1.0", "1.25", "1.5", "1.75", "2.0", "2.5", "3.0"},
                String.valueOf(opentrap.ui.UiScale.desired()));
        factor.addActionListener(e -> {
            try { opentrap.ui.UiScale.changeTo(Double.parseDouble(String.valueOf(factor.getSelectedItem())), opentrap.ui.Main.launchArgs); } catch (Exception ignore) { }
        });
        p.block("Scaling", SettingsPage.Kind.USER,
                "Scale the whole interface for high-density screens. Changing the scale factor restarts the app.",
                () -> SettingsPage.clearPrefix(s, "ui.scale."),
                configure, systemDpi, SettingsPage.labelled("Scale factor:", factor), Ui.note("Requires a restart to take effect."));
        p.block("Title bar appearance", SettingsPage.Kind.USER,
                "Draw the top-level menu inside the window's title bar, where the window manager allows it.",
                () -> s.setBool("ui.mergeTitleBar", true),
                SettingsPage.check(s, "ui.mergeTitleBar", true, "Merge top-level menu with system title bar"));
        JRadioButton[] zebra = SettingsPage.radios(s, "ui.zebra", "on", new String[]{"on", "off"}, "Zebra stripe", "No zebra stripe");
        p.block("Table appearance", SettingsPage.Kind.USER,
                "Whether tables alternate row colours.",
                () -> s.set("ui.zebra", "on"),
                Ui.row(preview(true), preview(false)), Ui.row(zebra[0], Box.createHorizontalStrut(80), zebra[1]));
        JRadioButton[] ev = SettingsPage.radios(s, "ui.issueEvidence", "grouped", new String[]{"grouped", "ungrouped"}, "Grouped evidence", "Ungrouped evidence");
        p.block("Issues", SettingsPage.Kind.USER,
                "Control how the evidence for an issue is displayed: grouped by request, or one item per piece of evidence.",
                () -> { s.set("ui.issueEvidence", "grouped"); s.setBool("ui.expandEvidence", false); },
                Ui.row(ev[0], Box.createHorizontalStrut(60), ev[1]),
                SettingsPage.check(s, "ui.expandEvidence", false, "Expand evidence groups by default"));
        p.block("Title bar actions", SettingsPage.Kind.USER,
                "Choose the actions shown as icons in the title bar, and the order in which they appear. The settings cog is always shown at the end.",
                () -> s.set("ui.titleActions", ""),
                Ui.note("Drag to reorder. Click the X to remove."),
                new TitleActions(s));
        return p;
    }

    private static JComponent preview(boolean zebra) {
        JPanel card = new JPanel(new GridLayout(4, 1));
        card.setPreferredSize(new Dimension(150, 70));
        card.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        for (int i = 0; i < 4; i++) {
            JPanel row = new JPanel();
            row.setBackground(zebra && i % 2 == 1 ? Theme.SURFACE : Theme.BG);
            card.add(row);
        }
        return card;
    }

    /** The reorderable list of title bar actions, with an add button and an X per row. */
    static final class TitleActions extends JPanel {
        static final String[] ALL = {"Open browser", "Open command palette", "Open search window"};
        private final Settings s;
        private final List<String> order = new ArrayList<>();
        TitleActions(Settings s) {
            super(new BorderLayout(0, 4));
            this.s = s;
            setOpaque(false);
            String cur = s.get("ui.titleActions", "");
            order.addAll(cur.isEmpty() ? List.of(ALL[0], ALL[1]) : List.of(cur.split("\\|")));
            rebuild();
        }
        private void save() { s.set("ui.titleActions", String.join("|", order)); }
        private void rebuild() {
            removeAll();
            JPanel top = new JPanel(new BorderLayout());
            top.setOpaque(false);
            JButton add = Glyphs.button(Glyphs.plus(16, Theme.ICON), "Add an action", () -> {
                List<String> missing = new ArrayList<>();
                for (String a : ALL) if (!order.contains(a)) missing.add(a);
                if (missing.isEmpty()) return;
                Object pick = JOptionPane.showInputDialog(this, "Action:", "Add title bar action", JOptionPane.PLAIN_MESSAGE, null, missing.toArray(), missing.get(0));
                if (pick != null) { order.add(String.valueOf(pick)); save(); rebuild(); }
            });
            top.add(add, BorderLayout.EAST);
            add(top, BorderLayout.NORTH);
            JPanel rows = new JPanel();
            rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
            rows.setOpaque(false);
            for (int i = 0; i < order.size(); i++) {
                final int idx = i;
                String name = order.get(i);
                JPanel row = new JPanel(new BorderLayout(8, 0));
                row.setOpaque(true);
                row.setBackground(Theme.SURFACE);
                row.setBorder(Ui.pad(4, 8, 4, 8));
                row.setMaximumSize(new Dimension(420, 32));
                Icon ic = switch (name) { case "Open browser" -> Glyphs.search(16, Theme.ICON); case "Open command palette" -> Glyphs.chevronRight(); default -> Glyphs.search(16, Theme.ICON); };
                JLabel l = new JLabel(name, ic, SwingConstants.LEADING);
                l.setFont(Ui.PLAIN);
                JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 2, 0));
                right.setOpaque(false);
                right.add(Glyphs.button(Glyphs.arrow(14, Theme.ICON, 2), "Move up", () -> { if (idx > 0) { order.add(idx - 1, order.remove(idx)); save(); rebuild(); } }));
                right.add(Glyphs.button(Glyphs.arrow(14, Theme.ICON, 1), "Move down", () -> { if (idx < order.size() - 1) { order.add(idx + 1, order.remove(idx)); save(); rebuild(); } }));
                right.add(Glyphs.button(Glyphs.cross(14, Theme.ICON), "Remove", () -> { order.remove(idx); save(); rebuild(); }));
                row.add(l, BorderLayout.CENTER);
                row.add(right, BorderLayout.EAST);
                rows.add(row);
                rows.add(Box.createVerticalStrut(4));
            }
            add(rows, BorderLayout.CENTER);
            revalidate();
            repaint();
        }
    }
}
