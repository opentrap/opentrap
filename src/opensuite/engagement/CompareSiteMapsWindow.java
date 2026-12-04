package opensuite.engagement;

import opensuite.core.HttpClient;
import opensuite.core.HttpMessage;
import opensuite.core.HttpService;
import opensuite.core.LogEntry;
import opensuite.core.SuiteContext;
import opensuite.ui.MessageEditor;
import opensuite.ui.Ui;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Compare site maps engagement tool, for access-control testing. It takes
 * the recorded URLs at or below the selected node and re-requests each one in
 * two sessions - once with the request's original cookies, once with the
 * cookies stripped (an unauthenticated user) - then shows, per URL, what each
 * session got back and whether the two look alike. A similar, successful
 * response in the stripped session is flagged as a possible access-control
 * failure.
 */
public class CompareSiteMapsWindow extends JFrame {

    private final SuiteContext ctx;
    private final HttpService svc;
    private final String path;
    private final List<LogEntry> targets = new ArrayList<>();
    private final List<SiteMapCompare.Row> rows = new ArrayList<>();

    private final DefaultTableModel model = new DefaultTableModel(
            new Object[]{"Method", "URL", "Session 1", "Len 1", "Session 2", "Len 2", "Verdict"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
        @Override public Class<?> getColumnClass(int c) {
            return (c == 3 || c == 5) ? Integer.class : String.class;
        }
    };
    private final JTable table = new JTable(model);
    private final MessageEditor reqView;
    private final MessageEditor respView;
    private final JLabel status = Ui.label("ready");
    private final JProgressBar progress = new JProgressBar();
    private final JButton run = Ui.primaryButton("Compare", "Re-request each URL with and without its cookies");
    private volatile boolean running;

    public CompareSiteMapsWindow(SuiteContext ctx, HttpService svc, HttpMessage req) {
        super("compare site maps");
        this.ctx = ctx;
        this.svc = svc;
        this.path = req == null || req.path() == null || req.path().isEmpty() ? "/" : req.path();
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        reqView = new MessageEditor(ctx, MessageEditor.REQUEST, false);
        respView = new MessageEditor(ctx, MessageEditor.RESPONSE, false);

        gatherTargets();

        Ui.styleTable(table);
        Ui.distributeWidths(table, 60, 360, 70, 55, 70, 55, 130);
        table.setRowSorter(new opensuite.ui.NumberSorter<>(table.getModel()));
        table.getSelectionModel().addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) showSelected(); });
        table.setDefaultRenderer(Object.class, new ConcernRenderer());

        run.addActionListener(e -> { if (!running) start(); });
        JButton export = Ui.button("Export", "Copy the comparison to the clipboard");
        export.addActionListener(e -> Toolkit.getDefaultToolkit().getSystemClipboard().setContents(
                new java.awt.datatransfer.StringSelection(exportText()), null));

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 3));
        bar.add(run);
        bar.add(export);
        bar.add(new JLabel("  "));
        bar.add(status);

        JTabbedPane lower = new JTabbedPane();
        lower.setFont(Ui.PLAIN);
        lower.addTab("Request", reqView);
        lower.addTab("Response", respView);
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, Ui.scroll(table), lower);
        split.setDividerSize(1);
        Ui.balance(split, 0.45);

        JPanel south = new JPanel(new BorderLayout(10, 0));
        south.setBorder(Ui.pad(3, 6, 3, 6));
        south.add(Ui.note("Re-requests the " + targets.size() + " URL(s) under " + svc.url() + path
                + " with their cookies and again with the cookies stripped. "
                + "A similar 2xx response in session 2 may be an access-control failure (shown in red)."),
                BorderLayout.CENTER);
        south.add(progress, BorderLayout.EAST);

        JPanel root = new JPanel(new BorderLayout(0, 6));
        root.setBorder(Ui.pad(8, 8, 8, 8));
        root.add(bar, BorderLayout.NORTH);
        root.add(split, BorderLayout.CENTER);
        root.add(south, BorderLayout.SOUTH);
        setContentPane(root);
        setSize(1000, 680);
        setLocationRelativeTo(ctx.frame());
    }

    /** The distinct in-scope requests with responses at or below the selected path. */
    private void gatherTargets() {
        Map<String, LogEntry> seen = new LinkedHashMap<>();
        for (LogEntry e : ctx.store().all()) {
            if (e.request() == null) continue;
            if (!e.service().host().equalsIgnoreCase(svc.host()) || e.service().port() != svc.port()) continue;
            if (!FindWindow.under(e.request().path(), path)) continue;
            seen.putIfAbsent(e.request().method() + " " + e.url(), e);
        }
        targets.addAll(seen.values());
    }

    private void start() {
        running = true;
        run.setEnabled(false);
        rows.clear();
        model.setRowCount(0);
        progress.setMaximum(Math.max(1, targets.size()));
        progress.setValue(0);
        status.setText("comparing ...");

        Thread t = new Thread(() -> {
            List<SiteMapCompare.Item> s1 = new ArrayList<>();
            List<SiteMapCompare.Item> s2 = new ArrayList<>();
            int done = 0;
            for (LogEntry e : targets) {
                if (!running) break;
                SiteMapCompare.Item withCookies = requestItem(e, false);
                SiteMapCompare.Item stripped = requestItem(e, true);
                if (withCookies != null) s1.add(withCookies);
                if (stripped != null) s2.add(stripped);
                int n = ++done;
                SwingUtilities.invokeLater(() -> { progress.setValue(n); status.setText(n + " of " + targets.size()); });
            }
            List<SiteMapCompare.Row> result = SiteMapCompare.compare(s1, s2, 0.05);
            SwingUtilities.invokeLater(() -> finish(result));
        }, "compare-site-maps");
        t.setDaemon(true);
        t.start();
    }

    /** Re-send one entry's request, optionally with its Cookie header removed. */
    private SiteMapCompare.Item requestItem(LogEntry e, boolean stripCookies) {
        HttpMessage req = new HttpMessage(e.request().raw().clone());
        if (stripCookies) req.removeHeader("Cookie");
        HttpClient.Options o = new HttpClient.Options();
        o.unpackGzip = true;
        o.followRedirects = false;
        HttpClient.Result r = new HttpClient().send(e.service(), req, o);
        if (!r.ok()) return null;
        return new SiteMapCompare.Item(e.request().method(), e.url(),
                r.response.statusCode(), r.response.body().length);
    }

    private void finish(List<SiteMapCompare.Row> result) {
        rows.addAll(result);
        int concerns = 0;
        for (SiteMapCompare.Row row : result) {
            if (row.accessControlConcern()) concerns++;
            model.addRow(new Object[]{row.method(), row.url(),
                    side(row.first()), row.first().present() ? row.first().length() : null,
                    side(row.second()), row.second().present() ? row.second().length() : null,
                    row.verdict().label});
        }
        running = false;
        run.setEnabled(true);
        status.setText("done - " + result.size() + " URL(s), " + concerns + " possible access-control concern(s)");
    }

    private static String side(SiteMapCompare.Side s) {
        return s.present() ? String.valueOf(s.status()) : "-";
    }

    private void showSelected() {
        int view = table.getSelectedRow();
        if (view < 0) return;
        int m = table.convertRowIndexToModel(view);
        if (m < 0 || m >= targets.size()) return;
        // Map the row back to one of the target entries by method+URL.
        String method = String.valueOf(model.getValueAt(m, 0));
        String url = String.valueOf(model.getValueAt(m, 1));
        for (LogEntry e : targets) {
            if (e.request().method().equals(method) && e.url().equals(url)) {
                reqView.setMessage(e.service(), e.request().copy());
                if (e.response() != null) respView.setMessage(e.service(), e.response().copy(), e.request());
                return;
            }
        }
    }

    private String exportText() {
        StringBuilder sb = new StringBuilder("method\turl\tsession1\tsession2\tverdict\n");
        for (SiteMapCompare.Row r : rows) {
            sb.append(r.method()).append('\t').append(r.url()).append('\t')
              .append(side(r.first())).append('\t').append(side(r.second())).append('\t')
              .append(r.verdict().label).append(r.accessControlConcern() ? "  (CONCERN)" : "").append('\n');
        }
        return sb.toString();
    }

    /** Paints the rows that are a possible access-control failure in the error colour. */
    private class ConcernRenderer extends javax.swing.table.DefaultTableCellRenderer {
        @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean sel,
                boolean focus, int row, int col) {
            Component c = super.getTableCellRendererComponent(t, v, sel, focus, row, col);
            int m = t.convertRowIndexToModel(row);
            boolean concern = m >= 0 && m < rows.size() && rows.get(m).accessControlConcern();
            if (!sel) c.setForeground(concern ? Ui.ERROR_RED : t.getForeground());
            return c;
        }
    }
}
