package opensuite.logger;

import opensuite.core.*;
import opensuite.ui.*;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.List;

/**
 * Central logger: every request/response the suite performs, from any tool
 * (proxy, browser, spider, scanner, intruder, repeater), in one combined view.
 * Reads the shared message store, which every tool records to.
 */
public class LoggerTool implements ToolModule {

    private SuiteContext ctx;
    private final Model model = new Model();
    private JTable table;
    private MessageEditor reqView, respView;
    private opensuite.ui.MessagePair pair;
    private String filter = "";
    /** The view filter: what of the log is shown. Nothing is hidden until the user says so. */
    private final opensuite.proxy.HistoryFilter viewFilter = opensuite.proxy.HistoryFilter.everything();

    @Override public String name() { return "logger"; }

    private volatile boolean loggingOn = true;
    private final JLabel viewFilterLabel = Ui.label("View filter: showing all items");

    @Override public void init(SuiteContext ctx) {
        this.ctx = ctx;
        ctx.store().addListener(new MessageStore.Listener() {
            @Override public void entryAdded(LogEntry e) {
                if (loggingOn) SwingUtilities.invokeLater(() -> model.add(e));
            }
            @Override public void entryUpdated(LogEntry e) { SwingUtilities.invokeLater(() -> model.updated(e)); }
            @Override public void entryRemoved(LogEntry e) { SwingUtilities.invokeLater(() -> model.remove(e)); }
            @Override public void reloaded(List<LogEntry> all) { SwingUtilities.invokeLater(() -> model.reload(all)); }
        });
    }

    @Override public Tab[] tabs() {
        table = new JTable(model);
        Ui.styleTable(table);
        // #, time, tool, method, host, path, query, params, status, length, timer, comment
        Ui.proportionalWidths(table, 92, 222, 111, 87, 222, 223, 222, 155, 133, 88, 222, 167);   // the reference's proportions
        Ui.centerCells(table);
        TableRowSorter<Model> sorter = new opensuite.ui.NumberSorter<>(model);
        table.setRowSorter(sorter);
        // Newest first, so the most recent entry stays at the top of the table.
        sorter.setSortKeys(java.util.List.of(new RowSorter.SortKey(0, SortOrder.DESCENDING)));

        reqView = new MessageEditor(ctx, MessageEditor.REQUEST, false);
        respView = new MessageEditor(ctx, MessageEditor.RESPONSE, false);
        respView.setInspectorOnly();   // the Logger keeps no notes; its side panel is the Inspector alone
        opensuite.ui.RowSelection.watch(table, model::at, this::showSelected);

        // Two bars, as in the reference: the capture filter with the logging switch,
        // then the view filter with the search box and the table menu.
        int capMb = ctx.settings().getInt(opensuite.core.ProjectOptions.AUDIT_MEMORY_MB, opensuite.core.ProjectOptions.DEFAULT_AUDIT_MEMORY_MB);
        JButton capture = Ui.filterButton();
        capture.setText("Capture filter: Logger memory limit set to " + capMb + "MB | Capturing requests up to 1MB; capturing responses up to 1MB");
        capture.addActionListener(e -> opensuite.ui.SettingsDialog.open(ctx.frame(), ctx, "Suite > Performance"));
        JCheckBox logging = Ui.switchBox("Logging on", true);
        logging.setToolTipText("Pause or resume logging of new traffic");
        logging.addActionListener(e -> loggingOn = logging.isSelected());
        JButton help = opensuite.ui.Glyphs.button(opensuite.ui.Glyphs.help(), "About the Logger", () -> JOptionPane.showMessageDialog(ctx.frame(),
                "All requests made by any tool, in real time. The capture filter limits what is stored; the view filter limits what is shown.",
                "Logger", JOptionPane.INFORMATION_MESSAGE));
        // Measured from the reference: the bars are 22px tall, the first 10px under the tab strip.
        logging.setBorder(Ui.pad(0, 2, 0, 6));
        help.setPreferredSize(new Dimension(help.getPreferredSize().width, Ui.tall(22)));
        logging.setPreferredSize(new Dimension(logging.getPreferredSize().width, Ui.tall(22)));
        JPanel captureBar = Ui.filterBar(capture, logging, help);
        captureBar.setBorder(Ui.pad(10, 10, 5, 3));

        viewFilterLabel.setText("View filter: Showing all items");
        JButton view = Ui.filterButton();
        view.setText(viewFilterLabel.getText());
        viewFilterLabel.addPropertyChangeListener("text", e -> view.setText(viewFilterLabel.getText()));
        view.addActionListener(e -> new opensuite.proxy.FilterDialog(SwingUtilities.getWindowAncestor(view), "Logger view filter",
                viewFilter, false, () -> model.reapply()).setVisible(true));
        JTextField search = Ui.searchField(22);
        search.setToolTipText("Show only entries containing this text");
        search.getDocument().addDocumentListener(new SimpleDoc(() -> { filter = search.getText(); model.reapply(); }));
        JButton kebab = opensuite.ui.Glyphs.menuButton("More", () -> {
            JPopupMenu m = opensuite.ui.TableLayoutMenu.build(table);
            m.addSeparator();
            JMenuItem export = new JMenuItem("Export log");
            export.setFont(Ui.PLAIN);
            export.addActionListener(e -> exportTraffic());
            JMenuItem clear = new JMenuItem("Clear log");
            clear.setFont(Ui.PLAIN);
            clear.addActionListener(e -> model.clear());
            m.add(export);
            m.add(clear);
            return m;
        });
        kebab.setBorder(Ui.pad(3, 10, 3, 5));
        JPanel viewBar = Ui.filterBar(view, search, kebab);
        viewBar.setBorder(Ui.pad(5, 10, 20, 3));   // the table starts 20px under the view filter
        JPanel bar = Ui.vbox(captureBar, viewBar);

        opensuite.ui.MessagePair detail = new opensuite.ui.MessagePair(reqView, respView);
        this.pair = detail;
        JScrollPane tableScroll = Ui.scrollPlain(table);
        tableScroll.setBorder(BorderFactory.createMatteBorder(1, 1, 1, 0, Theme.BORDER));   // a hairline down the left edge as well
        // The table ends on a hairline 2px above the divider, and the panes start 2px under it.
        JPanel tableWrap = new JPanel(new BorderLayout());
        tableWrap.setBackground(Theme.BG);
        tableWrap.setBorder(Ui.pad(0, 0, 2, 0));
        tableWrap.add(tableScroll, BorderLayout.CENTER);
        detail.setBorder(BorderFactory.createMatteBorder(2, 0, 0, 0, Theme.BG));
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tableWrap, detail);
        split.setDividerSize(1);
        // The table has three tenths of the height, and the pane beneath is plain until a row is chosen.
        Ui.balance(split, 0.3006);
        detail.setBlankBackground(Theme.BG);

        JPanel root = new JPanel(new BorderLayout());
        root.add(bar, BorderLayout.NORTH);
        root.add(split, BorderLayout.CENTER);
        return new Tab[]{ new Tab("logger", root) };
    }

    private void exportTraffic() {
        List<LogEntry> entries = new ArrayList<>(model.shown);
        if (entries.isEmpty()) {
            JOptionPane.showMessageDialog(ctx.frame(), "There is no traffic to export.",
                    "export", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        Object[] options = {"CSV", "HAR", "Cancel"};
        int choice = JOptionPane.showOptionDialog(ctx.frame(), "Export " + entries.size()
                        + " logged requests as:", "export traffic", JOptionPane.DEFAULT_OPTION,
                JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
        if (choice == 0) opensuite.report.Export.save(ctx.frame(), "opensuite-traffic.csv", opensuite.report.Export.trafficCsv(entries));
        else if (choice == 1) opensuite.report.Export.save(ctx.frame(), "opensuite-traffic.har", opensuite.report.Export.trafficHar(entries));
    }

    private void showSelected() {
        int row = table.getSelectedRow();
        pair.show(row < 0 ? null : model.at(table.convertRowIndexToModel(row)));
    }

    private boolean matches(LogEntry e) {
        if (!viewFilter.test(e)) return false;
        if (filter == null || filter.isBlank()) return true;
        String f = filter.toLowerCase();
        return e.url().toLowerCase().contains(f)
            || e.tool().toLowerCase().contains(f)
            || (e.request() != null && e.request().method().toLowerCase().contains(f))
            || String.valueOf(e.status()).contains(f);
    }

    private final class Model extends AbstractTableModel {
        private final String[] cols = {"#", "Time", "Tool", "Method", "Host", "Path", "Query",
                "Param count", "Status code", "Length", "Start response timer", "Comment"};
        private final List<LogEntry> all = new ArrayList<>();
        private final List<LogEntry> shown = new ArrayList<>();
        private final DateFormat fmt = new java.text.SimpleDateFormat("HH:mm:ss d MMM yyyy");

        void add(LogEntry e) {
            all.add(e);
            if (matches(e)) { shown.add(e); fireTableRowsInserted(shown.size() - 1, shown.size() - 1); }
            refreshFilterLabel();
        }
        void updated(LogEntry e) {
            int i = shown.indexOf(e);
            if (i >= 0) fireTableRowsUpdated(i, i);
            else if (matches(e) && all.contains(e)) reapply();
        }
        void reapply() {
            shown.clear();
            for (LogEntry e : all) if (matches(e)) shown.add(e);
            fireTableDataChanged();
            refreshFilterLabel();
        }
        void clear() { all.clear(); shown.clear(); fireTableDataChanged(); refreshFilterLabel(); }
        /** An entry the store dropped to stay within the audit traffic cap. */
        void remove(LogEntry e) {
            all.remove(e);
            int i = shown.indexOf(e);
            if (i >= 0) { shown.remove(i); fireTableRowsDeleted(i, i); refreshFilterLabel(); }
        }
        /** Replace the contents from a restored history in one go. */
        void reload(List<LogEntry> entries) { all.clear(); all.addAll(entries); reapply(); }
        private void refreshFilterLabel() {
            viewFilterLabel.setText(filter.isEmpty() && viewFilter.isEverything()
                    ? "View filter: Showing all items"
                    : filter.isEmpty() ? "View filter: " + viewFilter.summary()
                    : "View filter: Showing " + shown.size() + " of " + all.size() + " items");
        }
        LogEntry at(int r) { return (r >= 0 && r < shown.size()) ? shown.get(r) : null; }

        @Override public int getRowCount() { return shown.size(); }
        @Override public int getColumnCount() { return cols.length; }
        @Override public String getColumnName(int c) { return cols[c]; }
        @Override public Class<?> getColumnClass(int c) { return c == 0 ? Integer.class : String.class; }
        @Override public Object getValueAt(int r, int c) {
            LogEntry e = shown.get(r);
            return switch (c) {
                case 0 -> e.number();
                case 1 -> fmt.format(e.time());
                case 2 -> e.tool() == null || e.tool().isEmpty() ? "" : Character.toUpperCase(e.tool().charAt(0)) + e.tool().substring(1);
                case 3 -> e.request() == null ? "" : e.request().method();
                case 4 -> e.service() == null ? "" : e.service().host();
                case 5 -> e.request() == null ? "" : e.request().path();
                case 6 -> e.request() == null ? "" : e.request().query();
                case 7 -> e.request() == null ? "" : String.valueOf(e.request().parameters().size());
                case 8 -> e.status() == 0 ? "" : String.valueOf(e.status());
                case 9 -> e.responseLen() == 0 ? "" : String.valueOf(e.responseLen());
                case 10 -> e.durationMillis() < 0 ? "" : String.valueOf(e.durationMillis());
                case 11 -> e.notes() == null ? "" : e.notes();
                default -> "";
            };
        }
    }

    private static final class SimpleDoc implements javax.swing.event.DocumentListener {
        private final Runnable r;
        SimpleDoc(Runnable r) { this.r = r; }
        public void insertUpdate(javax.swing.event.DocumentEvent e)  { r.run(); }
        public void removeUpdate(javax.swing.event.DocumentEvent e)  { r.run(); }
        public void changedUpdate(javax.swing.event.DocumentEvent e) { r.run(); }
    }
}
