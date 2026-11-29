package opensuite.intruder;

import opensuite.core.HttpMode;
import opensuite.ui.OptionsPage;
import opensuite.ui.Ui;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.BufferedReader;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;

/**
 * The options tab: concurrency, redirect handling, and the response analysis
 * (grep-match, grep-extract and grep-payloads) whose rules each become a
 * column in the results table.
 */
public class OptionsPanel extends OptionsPage {

    // The reference's default flag list: common error, SQL and stack-trace markers.
    private static final String[] DEFAULT_GREP = {
        "error", "exception", "illegal", "invalid", "fail", "stack", "access",
        "directory", "file", "not found", "unknown", "SQL", "ODBC", "syntax", "ORA-"
    };

    private final JTextField threads = Ui.shortField("5");
    private final JTextField throttle = Ui.shortField("0");
    private final JComboBox<HttpMode> mode = Ui.combo(HttpMode.values());
    private final JCheckBox followRedirects = Ui.check("follow redirects", false);

    // Request headers.
    private final JCheckBox updateContentLength = Ui.check("update Content-Length header", true);
    private final JCheckBox setConnectionHeader = Ui.check("Set Connection header", true);

    // Error handling.
    private final JTextField retries = Ui.shortField("3");
    private final JTextField retryPause = Ui.shortField("2000");

    // Attack results.
    private final JCheckBox storeRequests = Ui.check("store requests", true);
    private final JCheckBox storeResponses = Ui.check("store responses", true);
    private final JCheckBox storeFullPayloads = Ui.check("Store full payloads", false);   // off by default, as the reference
    private final JCheckBox saveToProject = Ui.check("Save attack to project file", false);
    private final JCheckBox baselineRequest = Ui.check("make unmodified baseline request", true);
    private final JCheckBox dosMode = Ui.check("use denial-of-service mode (no results)", false);

    // Auto-pause: pause the attack when a flag expression appears (or is missing).
    private final JCheckBox autoPause = Ui.check("enable auto-pause", false);
    private final JRadioButton pauseAppears = Ui.radio("Pause if an expression in the list appears in a response", true);
    private final JRadioButton pauseMissing = Ui.radio("Pause if an expression in the list is missing from a response", false);

    private final DefaultTableModel grepModel =
            new DefaultTableModel(new Object[]{"Expression"}, 0) {
                @Override public boolean isCellEditable(int r, int c) { return false; }
            };
    private final JTable grepTable = new JTable(grepModel);
    private final JTextField grepEntry = Ui.field("");
    private final JRadioButton matchSimple = Ui.radio("simple string", true);
    private final JRadioButton matchRegex = Ui.radio("regex", false);
    private final JCheckBox matchCase = Ui.check("case sensitive match", false);
    private final JCheckBox matchNoHeaders = Ui.check("exclude HTTP headers", false);

    private final List<ResponseGrep.Extract> extracts = new ArrayList<>();
    private final DefaultTableModel extractModel =
            new DefaultTableModel(new Object[]{"Name", "Extract"}, 0) {
                @Override public boolean isCellEditable(int r, int c) { return false; }
            };
    private final JTable extractTable = new JTable(extractModel);

    private final JCheckBox payloadGrep = Ui.check("search responses for payload strings", false);
    private final JCheckBox payloadCase = Ui.check("case sensitive match", false);
    private final JCheckBox payloadNoHeaders = Ui.check("exclude HTTP headers", false);
    private final JCheckBox payloadEncoded = Ui.check("match against URL-encoded payloads as well", false);

    public OptionsPanel() {
        for (String g : DEFAULT_GREP) grepModel.addRow(new Object[]{g});
        Ui.styleTable(grepTable);
        Ui.setWidths(grepTable, 260);
        JScrollPane sp = Ui.scroll(grepTable);
        sp.setPreferredSize(new Dimension(280, 150));

        JButton add    = Ui.button("add");
        JButton load   = Ui.button("load ...", "load expressions from a file");
        JButton paste  = Ui.button("paste");
        JButton delete = Ui.button("delete");
        JButton clear  = Ui.button("clear");
        add.addActionListener(e -> addEntry());
        grepEntry.addActionListener(e -> addEntry());
        load.addActionListener(e -> load());
        paste.addActionListener(e -> paste());
        delete.addActionListener(e -> {
            int[] rows = grepTable.getSelectedRows();
            for (int i = rows.length - 1; i >= 0; i--) grepModel.removeRow(rows[i]);
        });
        clear.addActionListener(e -> grepModel.setRowCount(0));

        JPanel grepPanel = new JPanel(new BorderLayout(8, 4));
        grepPanel.setOpaque(false);
        grepPanel.add(sp, BorderLayout.CENTER);
        grepPanel.add(Ui.buttonColumn(add, load, paste, delete, clear), BorderLayout.EAST);
        grepPanel.add(Ui.row(grepEntry, add), BorderLayout.SOUTH);

        // In the reference's order. Each section's second gutter mark puts it
        // back as a new attack has it.
        restore = () -> saveToProject.setSelected(false);
        section("Save attack",
                Ui.note("Use this setting to save the attack with the project when it finishes. A saved attack is kept in a folder "
                        + "beside the project file and can be opened again from Intruder > Open saved attack."),
                saveToProject);
        restore = () -> { updateContentLength.setSelected(true); setConnectionHeader.setSelected(true); };
        section("Request headers",
                Ui.note("These settings control whether Intruder updates the configured request headers during attacks."),
                updateContentLength, setConnectionHeader);
        restore = () -> { retries.setText("3"); retryPause.setText("2000"); };
        section("Error handling",
                Ui.note("These settings control how Intruder handles network errors during the attack."),
                OptionsPage.fieldRow("Number of retries on network failure:", retries, ""),
                OptionsPage.fieldRow("Pause before retry (milliseconds):", retryPause, ""));
        restore = () -> { storeRequests.setSelected(true); storeResponses.setSelected(true); storeFullPayloads.setSelected(false);
                          baselineRequest.setSelected(true); dosMode.setSelected(false); };
        section("Attack results",
                Ui.note("These settings control what information is captured in attack results. A baseline "
                        + "request sends the original, unmarked request first so the results can be compared "
                        + "against it. Denial-of-service mode sends the requests but stores no results."),
                storeRequests, storeResponses, baselineRequest, dosMode, storeFullPayloads);

        ButtonGroup pauseGroup = new ButtonGroup();
        pauseGroup.add(pauseAppears);
        pauseGroup.add(pauseMissing);
        autoPause.addActionListener(e -> syncAutoPause());
        syncAutoPause();
        restore = () -> { autoPause.setSelected(false); pauseAppears.setSelected(true); syncAutoPause(); };
        JPanel pauseOptions = new JPanel(new BorderLayout(22, 0));
        pauseOptions.setOpaque(false);
        JLabel optionsLabel = Ui.label("Options:");
        optionsLabel.setVerticalAlignment(SwingConstants.TOP);
        optionsLabel.setBorder(Ui.pad(3, 0, 0, 0));
        pauseOptions.add(optionsLabel, BorderLayout.WEST);
        pauseAppears.setPreferredSize(new Dimension(pauseAppears.getPreferredSize().width, 20));
        pauseMissing.setPreferredSize(new Dimension(pauseMissing.getPreferredSize().width, 20));
        pauseOptions.add(opensuite.ui.Sections.column(5, pauseAppears, pauseMissing), BorderLayout.CENTER);
        section("Auto-pause attack",
                Ui.note("Use this setting to automatically pause the attack when a grep-match flag expression "
                        + "appears or is missing in a response."),
                autoPause, opensuite.ui.Sections.gap(5), pauseOptions);
        restore = () -> { grepModel.setRowCount(0); for (String g : DEFAULT_GREP) grepModel.addRow(new Object[]{g});
                          matchSimple.setSelected(true); matchCase.setSelected(false); matchNoHeaders.setSelected(false); };
        section("Grep - Match",
                Ui.note("These settings can be used to flag result items containing specified expressions. Each "
                        + "expression adds a column to the results table."),
                grepPanel,
                OptionsPage.labelRow("Match type:", Ui.row(matchSimple, matchRegex)),
                matchCase, matchNoHeaders);

        ButtonGroup matchType = new ButtonGroup();
        matchType.add(matchSimple);
        matchType.add(matchRegex);

        Ui.styleTable(extractTable);
        Ui.setWidths(extractTable, 120, 300);
        JScrollPane xsp = Ui.scroll(extractTable);
        xsp.setPreferredSize(new Dimension(420, 110));
        JButton xAdd    = Ui.button("add");
        JButton xEdit   = Ui.button("edit");
        JButton xRemove = Ui.button("remove");
        JButton xDup    = Ui.button("duplicate");
        JButton xUp     = Ui.button("up");
        JButton xDown   = Ui.button("down");
        JButton xClear  = Ui.button("clear");
        xAdd.addActionListener(e -> editExtract(-1));
        xEdit.addActionListener(e -> editExtract(extractTable.getSelectedRow()));
        xRemove.addActionListener(e -> {
            int[] rows = extractTable.getSelectedRows();
            for (int i = rows.length - 1; i >= 0; i--) extracts.remove(rows[i]);
            refreshExtracts();
        });
        xDup.addActionListener(e -> {
            int r = extractTable.getSelectedRow();
            if (r >= 0 && r < extracts.size()) { extracts.add(r + 1, extracts.get(r)); refreshExtracts(); selectExtract(r + 1); }
        });
        xUp.addActionListener(e -> moveExtract(extractTable.getSelectedRow(), -1));
        xDown.addActionListener(e -> moveExtract(extractTable.getSelectedRow(), 1));
        xClear.addActionListener(e -> { extracts.clear(); refreshExtracts(); });
        extractTable.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) editExtract(extractTable.getSelectedRow());
            }
        });
        JPanel extractPanel = new JPanel(new BorderLayout(8, 4));
        extractPanel.setOpaque(false);
        extractPanel.add(xsp, BorderLayout.CENTER);
        extractPanel.add(Ui.buttonColumn(xAdd, xEdit, xRemove, xDup, xUp, xDown, xClear), BorderLayout.EAST);
        restore = () -> { extracts.clear(); refreshExtracts(); };
        section("Grep - Extract",
                Ui.note("Extract useful information from each response into the results "
                        + "table, such as a token, an error message or a user name. Each "
                        + "rule adds a column."),
                extractPanel);

        payloadGrep.addActionListener(e -> syncPayloadGrep());
        syncPayloadGrep();
        restore = () -> { payloadGrep.setSelected(false); payloadCase.setSelected(false); payloadNoHeaders.setSelected(false);
                          payloadEncoded.setSelected(false); syncPayloadGrep(); };
        section("Grep - Payloads",
                Ui.note("Flag result items whose response reflects the payload that was "
                        + "submitted. Adds a column counting the reflections."),
                payloadGrep,
                OptionsPage.indent(payloadCase, 20),
                OptionsPage.indent(payloadNoHeaders, 20),
                OptionsPage.indent(payloadEncoded, 20));
        restore = () -> followRedirects.setSelected(false);
        section("Redirections",
                Ui.note("These settings control how Intruder handles redirections when performing attacks."),
                followRedirects);
        restore = () -> mode.setSelectedIndex(0);
        section("HTTP version",
                Ui.note("These settings control which HTTP version Intruder uses for the attack. HTTP/1 is raw and "
                        + "byte-exact; HTTP/2 and auto use the JDK transport."),
                OptionsPage.labelRow("Send requests over:", mode));
        restore = null;
    }

    /** What the next section's restore mark does; set just before each {@link #section} call. */
    private Runnable restore;

    @Override protected JComponent secondMark(String title) {
        final Runnable r = restore;
        if (r == null) return null;
        JButton b = opensuite.ui.Glyphs.button(opensuite.ui.Glyphs.restore(21, opensuite.ui.Theme.TEXT),
                "Restore this section's defaults", r);
        b.setBorder(Ui.pad(6, 0, 0, 0));
        return b;
    }

    private void syncAutoPause() {
        boolean on = autoPause.isSelected();
        pauseAppears.setEnabled(on);
        pauseMissing.setEnabled(on);
    }

    private void selectExtract(int row) {
        if (row >= 0 && row < extractTable.getRowCount()) extractTable.setRowSelectionInterval(row, row);
    }

    private void moveExtract(int row, int delta) {
        int to = row + delta;
        if (row < 0 || to < 0 || to >= extracts.size()) return;
        ResponseGrep.Extract moved = extracts.remove(row);
        extracts.add(to, moved);
        refreshExtracts();
        selectExtract(to);
    }

    private void syncPayloadGrep() {
        boolean on = payloadGrep.isSelected();
        payloadCase.setEnabled(on);
        payloadNoHeaders.setEnabled(on);
        payloadEncoded.setEnabled(on);
    }

    private void refreshExtracts() {
        extractModel.setRowCount(0);
        for (ResponseGrep.Extract x : extracts) {
            extractModel.addRow(new Object[]{x.caption(), describe(x)});
        }
    }

    /** A one-line summary of what a rule extracts, for the rule table. */
    static String describe(ResponseGrep.Extract x) {
        if (x.regex() != null && !x.regex().isEmpty()) return "regex: " + x.regex();
        String start = x.startAfter() == null || x.startAfter().isEmpty()
                ? "from the start" : "after \"" + x.startAfter() + "\"";
        String end = x.endAt() == null || x.endAt().isEmpty()
                ? "to the end of the line" : "up to \"" + x.endAt() + "\"";
        return start + " " + end;
    }

    /** Add a rule (row below zero) or edit the one at {@code row}. */
    private void editExtract(int row) {
        ResponseGrep.Extract cur = row >= 0 && row < extracts.size() ? extracts.get(row) : null;
        if (row >= 0 && cur == null) return;

        JTextField name = Ui.field(cur == null ? "" : cur.name());
        JTextField start = Ui.field(cur == null ? "" : cur.startAfter());
        JTextField end = Ui.field(cur == null ? "" : cur.endAt());
        JTextField regex = Ui.field(cur == null ? "" : cur.regex());
        JTextField max = Ui.shortField(String.valueOf(cur == null ? 100 : cur.maxLength()));
        JCheckBox cs = Ui.check("case sensitive match", cur != null && cur.caseSensitive());
        JCheckBox noHeaders = Ui.check("exclude HTTP headers", cur != null && cur.excludeHeaders());

        JPanel form = Ui.form(
                "column name:", name,
                "start after expression:", start,
                "end at delimiter:", end,
                "or extract by regex:", regex,
                "maximum capture length:", Ui.natural(max));
        JPanel body = Ui.vbox(
                Ui.note("Give the text that comes just before the value and the delimiter "
                        + "that ends it, or a regex whose first group is the value. With no "
                        + "end delimiter the value runs to the end of the line."),
                form, cs, noHeaders);
        int ok = JOptionPane.showConfirmDialog(this, body, "define extract grep item",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (ok != JOptionPane.OK_OPTION) return;
        if (start.getText().isEmpty() && regex.getText().isEmpty()) return;

        int limit;
        try { limit = Math.max(0, Integer.parseInt(max.getText().trim())); }
        catch (Exception ex) { limit = 100; }
        ResponseGrep.Extract x = new ResponseGrep.Extract(name.getText().trim(), start.getText(),
                end.getText(), regex.getText(), cs.isSelected(), noHeaders.isSelected(), limit);
        if (cur == null) extracts.add(x); else extracts.set(row, x);
        refreshExtracts();
    }

    private void addEntry() {
        String t = grepEntry.getText().trim();
        if (t.isEmpty()) return;
        grepModel.addRow(new Object[]{t});
        grepEntry.setText("");
    }

    private void load() {
        JFileChooser fc = new JFileChooser();
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try (BufferedReader r = new BufferedReader(new FileReader(fc.getSelectedFile()))) {
            String line;
            while ((line = r.readLine()) != null) if (!line.isEmpty()) grepModel.addRow(new Object[]{line});
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "could not read file: " + ex.getMessage());
        }
    }

    private void paste() {
        try {
            String data = (String) Toolkit.getDefaultToolkit().getSystemClipboard()
                    .getData(java.awt.datatransfer.DataFlavor.stringFlavor);
            if (data == null) return;
            for (String line : data.split("\r\n|\r|\n")) if (!line.isEmpty()) grepModel.addRow(new Object[]{line});
        } catch (Exception ignored) {}
    }

    // ---------------- accessors ----------------

    /** Start from the suite-wide defaults kept under Settings > Intruder. */
    public void applyDefaults(opensuite.core.Settings s) {
        threads.setText(String.valueOf(s.getInt(IntruderSettingsPanel.THREADS_KEY, 5)));
        throttle.setText(String.valueOf(s.getInt(IntruderSettingsPanel.THROTTLE_KEY, 0)));
        followRedirects.setSelected(s.getBool(IntruderSettingsPanel.REDIRECTS_KEY, false));
    }

    public int threads() {
        try { return Math.max(1, Integer.parseInt(threads.getText().trim())); }
        catch (Exception e) { return 5; }
    }

    public boolean followRedirects() { return followRedirects.isSelected(); }

    public long throttleMs() {
        try { return Math.max(0, Long.parseLong(throttle.getText().trim())); }
        catch (Exception e) { return 0; }
    }

    public HttpMode mode() {
        HttpMode m = (HttpMode) mode.getSelectedItem();
        return m == null ? HttpMode.HTTP_1 : m;
    }

    private static int intOf(JTextField f, int def) {
        try { return Math.max(0, Integer.parseInt(f.getText().trim())); } catch (Exception e) { return def; }
    }

    /** The error-handling, header and result-capture options, bundled for the attack engine. */
    public AttackEngine.Options engineOptions() {
        AttackEngine.Options o = new AttackEngine.Options();
        o.updateContentLength = updateContentLength.isSelected();
        o.setConnectionHeader = setConnectionHeader.isSelected();
        o.retries = intOf(retries, 3);
        o.retryPauseMs = intOf(retryPause, 2000);
        o.storeRequests = storeRequests.isSelected();
        o.storeResponses = storeResponses.isSelected();
        o.storeFullPayloads = storeFullPayloads.isSelected();
        o.saveToProject = saveToProject.isSelected();
        o.baselineRequest = baselineRequest.isSelected();
        o.dosMode = dosMode.isSelected();
        o.autoPause = autoPause.isSelected();
        o.pauseOnMissing = autoPause.isSelected() && pauseMissing.isSelected();
        return o;
    }

    /** The response analysis for the next attack, as configured on this tab. */
    public ResponseGrep responseGrep() {
        return new ResponseGrep(
                new ResponseGrep.Match(grepExpressions(), matchRegex.isSelected(),
                        matchCase.isSelected(), matchNoHeaders.isSelected()),
                extracts,
                new ResponseGrep.Payloads(payloadGrep.isSelected(), payloadCase.isSelected(),
                        payloadNoHeaders.isSelected(), payloadEncoded.isSelected()));
    }

    public List<String> grepExpressions() {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < grepModel.getRowCount(); i++) {
            String s = String.valueOf(grepModel.getValueAt(i, 0));
            if (s != null && !s.isEmpty()) out.add(s);
        }
        return out;
    }
}
