package opentrap.intruder;

import opentrap.core.HttpMode;
import opentrap.ui.OptionsPage;
import opentrap.ui.Ui;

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

    private static final String[] DEFAULT_GREP = {"error", "exception", "sql", "warning", "fail"};

    private final JTextField threads = Ui.shortField("5");
    private final JTextField throttle = Ui.shortField("0");
    private final JComboBox<HttpMode> mode = Ui.combo(HttpMode.values());
    private final JCheckBox followRedirects = Ui.check("follow redirects", false);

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

        section("timing",
                Ui.note("The number of concurrent request threads used to run the attack, "
                        + "and an optional pause between requests on each thread."),
                OptionsPage.fieldRow("number of threads:", threads, ""),
                OptionsPage.fieldRow("throttle (ms):", throttle, ""));
        section("protocol",
                Ui.note("HTTP/1 is raw and byte-exact; HTTP/2 and auto use the JDK transport."),
                OptionsPage.labelRow("send requests over:", mode));
        section("redirects", followRedirects);
        section("grep - match",
                Ui.note("Flag result items whose response contains these expressions. Each "
                        + "expression adds a column to the results table."),
                grepPanel,
                OptionsPage.labelRow("match type:", Ui.row(matchSimple, matchRegex)),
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
        JButton xClear  = Ui.button("clear");
        xAdd.addActionListener(e -> editExtract(-1));
        xEdit.addActionListener(e -> editExtract(extractTable.getSelectedRow()));
        xRemove.addActionListener(e -> {
            int[] rows = extractTable.getSelectedRows();
            for (int i = rows.length - 1; i >= 0; i--) extracts.remove(rows[i]);
            refreshExtracts();
        });
        xClear.addActionListener(e -> { extracts.clear(); refreshExtracts(); });
        extractTable.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) editExtract(extractTable.getSelectedRow());
            }
        });
        JPanel extractPanel = new JPanel(new BorderLayout(8, 4));
        extractPanel.setOpaque(false);
        extractPanel.add(xsp, BorderLayout.CENTER);
        extractPanel.add(Ui.buttonColumn(xAdd, xEdit, xRemove, xClear), BorderLayout.EAST);
        section("grep - extract",
                Ui.note("Extract useful information from each response into the results "
                        + "table, such as a token, an error message or a user name. Each "
                        + "rule adds a column."),
                extractPanel);

        payloadGrep.addActionListener(e -> syncPayloadGrep());
        syncPayloadGrep();
        section("grep - payloads",
                Ui.note("Flag result items whose response reflects the payload that was "
                        + "submitted. Adds a column counting the reflections."),
                payloadGrep,
                OptionsPage.indent(payloadCase, 20),
                OptionsPage.indent(payloadNoHeaders, 20),
                OptionsPage.indent(payloadEncoded, 20));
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
    public void applyDefaults(opentrap.core.Settings s) {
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
