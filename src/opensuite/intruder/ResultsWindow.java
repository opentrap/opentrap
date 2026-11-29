package opensuite.intruder;

import opensuite.core.HttpMessage;
import opensuite.core.HttpService;
import opensuite.core.SuiteContext;
import opensuite.ui.MessageEditor;
import opensuite.ui.Ui;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/**
 * A detached window showing the live results of one Intruder attack: a sortable
 * table of exchanges, request and response viewers, a status line and a
 * progress bar. There is one window per attack.
 */
public class ResultsWindow extends JFrame {

    /** One row of attack output. */
    public record Result(int number, String payload, HttpService svc, HttpMessage request,
                         HttpMessage response, int status, int length, long millis,
                         String error, Object[] extra) {}

    private final int fixedColumns;
    private final DefaultTableModel model;
    private final JTable table;
    private final List<Result> rows = new ArrayList<>();

    private final MessageEditor reqEditor;
    private final MessageEditor respEditor;
    private final JLabel status = Ui.label("waiting");
    private final JProgressBar progress = new JProgressBar();
    private java.util.function.Consumer<Boolean> pauseControl;

    private final List<String> extraNames;
    private final Class<?>[] extraClasses;
    /** True for an attack opened from a file: nothing is running, so there is nothing to pause or stop. */
    private final boolean saved;
    private final SuiteContext suite;

    public ResultsWindow(SuiteContext ctx, int attackNumber, ResponseGrep grep) {
        this(ctx, "intruder attack " + attackNumber, grep.columnNames(), grep.columnClasses(), false);
    }

    private ResultsWindow(SuiteContext ctx, String title, List<String> extraNames, Class<?>[] extraClasses, boolean saved) {
        super(title);
        this.extraNames = new ArrayList<>(extraNames);
        this.extraClasses = extraClasses;
        this.saved = saved;
        this.suite = ctx;
        if (!saved) LIVE.add(this);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent e) { confirmClose(); }
        });

        List<String> cols = new ArrayList<>(List.of(
                "#", "Payload", "Status", "Length", "Time (ms)", "Error"));
        cols.addAll(extraNames);
        fixedColumns = 6;

        model = new DefaultTableModel(cols.toArray(), 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
            @Override public Class<?> getColumnClass(int c) {
                if (c >= fixedColumns) return extraClasses[c - fixedColumns];
                return switch (c) {
                    case 0, 2, 3 -> Integer.class;
                    case 4 -> Long.class;
                    default -> String.class;
                };
            }
        };
        table = new JTable(model);
        Ui.styleTable(table);
        Ui.centerCells(table);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        table.setColumnSelectionAllowed(false);
        table.setAutoCreateRowSorter(true);
        Ui.newestFirst(table, 0);
        table.getTableHeader().setToolTipText(
                "click column to sort ascending (SHIFT-click = descending)");
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) showSelected();
        });
        int[] widths = new int[cols.size()];
        widths[0] = 55; widths[1] = 170; widths[2] = 70; widths[3] = 70; widths[4] = 85; widths[5] = 150;
        for (int i = fixedColumns; i < widths.length; i++) widths[i] = 95;
        Ui.setWidths(table, widths);

        JScrollPane tableScroll = Ui.scroll(table);
        tableScroll.setPreferredSize(new Dimension(640, 260));
        tableScroll.getVerticalScrollBar().setUnitIncrement(25);

        reqEditor = new MessageEditor(ctx, MessageEditor.REQUEST, false);
        respEditor = new MessageEditor(ctx, MessageEditor.RESPONSE, false);
        JSplitPane viewers = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, reqEditor, respEditor);
        viewers.setDividerSize(1);
        Ui.balance(viewers, 0.5);

        JSplitPane outer = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tableScroll, viewers);
        outer.setDividerSize(1);
        Ui.balance(outer, 0.45);

        JPanel south = new JPanel(new BorderLayout(20, 0));
        south.setBorder(Ui.pad(3, 6, 3, 6));
        south.add(status, BorderLayout.WEST);
        south.add(progress, BorderLayout.CENTER);

        setLayout(new BorderLayout());
        add(buildToolbar(), BorderLayout.NORTH);
        add(outer, BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);
        setSize(820, 560);
        setLocationRelativeTo(ctx.frame());
    }

    private JComponent buildToolbar() {
        JToggleButton pause = new JToggleButton("Pause");
        pause.setFont(Ui.PLAIN);
        pause.setFocusable(false);
        pause.addActionListener(e -> {
            boolean p = pause.isSelected();
            pause.setText(p ? "resume" : "pause");
            if (pauseControl != null) pauseControl.accept(p);
        });
        pause.setVisible(!saved);
        JButton export = Ui.button("export CSV", "save the results table to a CSV file");
        export.addActionListener(e -> exportCsv());
        JButton save = Ui.button("save attack", "save the results, with every request and response, to reopen later");
        save.addActionListener(e -> saveAttack());

        JTextField filter = Ui.field("");
        filter.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e)  { applyFilter(filter.getText()); }
            public void removeUpdate(javax.swing.event.DocumentEvent e)  { applyFilter(filter.getText()); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { applyFilter(filter.getText()); }
        });

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 3));
        bar.add(pause);
        bar.add(export);
        bar.add(save);
        bar.add(new JSeparator(SwingConstants.VERTICAL));
        bar.add(Ui.label("filter:"));
        bar.add(filter);
        return bar;
    }

    @SuppressWarnings("unchecked")
    private void applyFilter(String text) {
        javax.swing.RowSorter<?> rs = table.getRowSorter();
        if (!(rs instanceof javax.swing.table.TableRowSorter)) return;
        javax.swing.table.TableRowSorter<javax.swing.table.TableModel> sorter =
                (javax.swing.table.TableRowSorter<javax.swing.table.TableModel>) rs;
        if (text == null || text.isEmpty()) { sorter.setRowFilter(null); return; }
        try { sorter.setRowFilter(javax.swing.RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(text))); }
        catch (Exception ex) { sorter.setRowFilter(null); }
    }

    private void exportCsv() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("export results to CSV");
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try (java.io.PrintWriter w = new java.io.PrintWriter(fc.getSelectedFile(), java.nio.charset.StandardCharsets.UTF_8)) {
            int cols = model.getColumnCount();
            StringBuilder header = new StringBuilder();
            for (int c = 0; c < cols; c++) { if (c > 0) header.append(','); header.append(csv(model.getColumnName(c))); }
            w.println(header);
            for (int r = 0; r < model.getRowCount(); r++) {
                StringBuilder line = new StringBuilder();
                for (int c = 0; c < cols; c++) {
                    if (c > 0) line.append(',');
                    Object v = model.getValueAt(r, c);
                    line.append(csv(v == null ? "" : v.toString()));
                }
                w.println(line);
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "export failed: " + ex.getMessage());
        }
    }

    private static String csv(String s) {
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            return '"' + s.replace("\"", "\"\"") + '"';
        }
        return s;
    }

    public void setPauseControl(java.util.function.Consumer<Boolean> c) { this.pauseControl = c; }

    /** Save this attack to a file that Intruder > Open saved attack reads back. */
    private boolean saveAttack() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("save attack");
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Saved attack (*." + AttackFile.EXTENSION + ")", AttackFile.EXTENSION));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return false;
        java.io.File f = fc.getSelectedFile();
        if (!f.getName().contains(".")) f = new java.io.File(f.getParentFile(), f.getName() + "." + AttackFile.EXTENSION);
        if (f.exists() && JOptionPane.showConfirmDialog(this, f.getName() + " already exists. Replace it?", "Save attack",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) return false;
        try (java.io.OutputStream out = new java.io.FileOutputStream(f)) {
            AttackFile.write(out, getTitle(), extraNames, extraClasses, new ArrayList<>(rows));
            status.setText("saved " + rows.size() + " results to " + f.getName());
            return true;
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Could not save the attack: " + ex.getMessage(), "Save attack", JOptionPane.ERROR_MESSAGE);
            return false;
        }
    }

    /** Ask for a saved attack file and show it in a results window of its own. */
    public static void openSaved(SuiteContext ctx, Component parent) {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("open saved attack");
        // Attacks kept with the project are in the folder beside its file.
        if (ctx != null && ctx.projectFile() != null && attackFolder(ctx.projectFile()).isDirectory()) {
            fc.setCurrentDirectory(attackFolder(ctx.projectFile()));
        }
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Saved attack (*." + AttackFile.EXTENSION + ")", AttackFile.EXTENSION));
        if (fc.showOpenDialog(parent) != JFileChooser.APPROVE_OPTION) return;
        java.io.File f = fc.getSelectedFile();
        try (java.io.InputStream in = new java.io.FileInputStream(f)) {
            AttackFile.Saved s = AttackFile.read(in);
            String title = (s.title() == null || s.title().isBlank() ? "intruder attack" : s.title()) + " (saved: " + f.getName() + ")";
            ResultsWindow w = new ResultsWindow(ctx, title, s.extraColumns(), s.extraClasses(), true);
            w.setTotal(s.results().size());
            for (Result r : s.results()) w.addResult(r);
            w.finished();
            w.setVisible(true);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(parent, "Could not open the attack: " + ex.getMessage(), "Open saved attack", JOptionPane.ERROR_MESSAGE);
        }
    }

    /** Attack windows that are open or running out of sight, newest last. */
    private static final List<ResultsWindow> LIVE = new java.util.concurrent.CopyOnWriteArrayList<>();
    public static List<ResultsWindow> live() { return LIVE; }

    private volatile boolean done;

    /**
     * Closing follows Settings &gt; Tools &gt; Intruder: a running attack carries
     * on out of sight, is deleted, or the user is asked; a finished one is
     * saved with the project, kept in memory (out of sight, still listed under
     * Intruder > Attack results), deleted, or the user is asked.
     */
    private void confirmClose() {
        if (saved || keptWithProject) { discard(); return; }
        opensuite.core.Settings s = suite == null ? null : suite.settings();
        if (!done) {
            String how = s == null ? "ask" : s.get(IntruderSettingsPanel.CLOSE_RUNNING, "ask");
            if ("ask".equals(how)) {
                opensuite.ui.NoticeDialog.Answer a = opensuite.ui.NoticeDialog.ask(this, opensuite.ui.NoticeDialog.Kind.INFO,
                        "Close attack?", "This attack is still running. In the background it carries on, and stays listed under "
                                + "Intruder > Attack results.", null, null, "Remember my choice", 1,
                        "Continue in background", "Discard");
                how = a.button() == 0 ? "background" : a.button() == 1 ? "delete" : "cancel";
                if (a.ticked() && !a.dismissed() && s != null) s.set(IntruderSettingsPanel.CLOSE_RUNNING, how);
            }
            if ("background".equals(how)) setVisible(false);   // still listed under Intruder > Attack results
            else if ("delete".equals(how)) discard();
            return;
        }
        String how = s == null ? "ask" : s.get(IntruderSettingsPanel.CLOSE_FINISHED, "ask");
        if ("ask".equals(how)) {
            opensuite.ui.NoticeDialog.Answer a = opensuite.ui.NoticeDialog.ask(this, opensuite.ui.NoticeDialog.Kind.INFO,
                    "Save attack?", "If you keep the attack in memory, you can open it again from Intruder > Attack results "
                            + "until you close Open Suite.", null, null, "Remember my choice", 2,
                    "Save to project file", "Keep in memory", "Discard");
            how = a.button() == 0 ? "save" : a.button() == 1 ? "memory" : a.button() == 2 ? "delete" : "cancel";
            if (a.ticked() && !a.dismissed() && s != null) s.set(IntruderSettingsPanel.CLOSE_FINISHED, how);
        }
        if ("save".equals(how)) { if (saveWithProject()) discard(); }
        else if ("memory".equals(how)) setVisible(false);
        else if ("delete".equals(how)) discard();
    }

    /** Stop the attack if it is running and let the window go. */
    private void discard() {
        if (!saved && !done && onClose != null) onClose.run();
        LIVE.remove(this);
        dispose();
    }

    /**
     * Keep a finished attack with the project: in a folder beside the project
     * file, where Intruder > Open saved attack starts looking. A project that
     * has no file yet asks where to put it instead.
     */
    private boolean saveWithProject() {
        java.io.File project = suite == null ? null : suite.projectFile();
        if (project == null) return saveAttack();
        java.io.File dir = attackFolder(project);
        if (!dir.isDirectory() && !dir.mkdirs()) return saveAttack();
        String base = getTitle().replaceAll("[^A-Za-z0-9._-]+", "-");
        java.io.File f = new java.io.File(dir, base + "." + AttackFile.EXTENSION);
        for (int n = 2; f.exists(); n++) f = new java.io.File(dir, base + "-" + n + "." + AttackFile.EXTENSION);
        try (java.io.OutputStream out = new java.io.FileOutputStream(f)) {
            AttackFile.write(out, getTitle(), extraNames, extraClasses, new ArrayList<>(rows));
            return true;
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Could not save the attack: " + ex.getMessage(), "Save attack", JOptionPane.ERROR_MESSAGE);
            return false;
        }
    }

    /** Where a project keeps its saved attacks: a folder named after the project file. */
    public static java.io.File attackFolder(java.io.File project) {
        return new java.io.File(project.getAbsoluteFile().getParentFile(), project.getName() + ".attacks");
    }

    private Runnable onClose;
    public void setOnClose(Runnable r) { this.onClose = r; }

    /** Set the total number of requests expected. */
    public void setTotal(int total) {
        SwingUtilities.invokeLater(() -> {
            progress.setMaximum(Math.max(total, 1));
            progress.setValue(0);
            status.setText("0 of " + total + " requests");
        });
    }

    /** Append one completed result. Safe to call off the EDT. */
    public void addResult(Result r) {
        SwingUtilities.invokeLater(() -> {
            rows.add(r);
            Object[] row = new Object[model.getColumnCount()];
            row[0] = r.number();
            row[1] = r.payload();
            row[2] = r.status() > 0 ? r.status() : null;
            row[3] = r.response() != null ? r.length() : null;
            row[4] = r.millis();
            row[5] = r.error() == null ? "" : r.error();
            for (int i = 0; i < r.extra().length && fixedColumns + i < row.length; i++) {
                row[fixedColumns + i] = r.extra()[i];
            }
            model.addRow(row);
            progress.setValue(progress.getValue() + 1);
            status.setText(model.getRowCount() + " of " + progress.getMaximum() + " requests");
            if (model.getRowCount() == 1) table.setRowSelectionInterval(0, 0);
        });
    }

    /** Settings > Save attack: write the attack beside the project file when it finishes. */
    public void setSaveToProject(boolean on) { saveToProject = on; }
    private volatile boolean saveToProject;
    private volatile boolean keptWithProject;

    public void finished() {
        done = true;
        if (saveToProject && !keptWithProject) {
            SwingUtilities.invokeLater(() -> { if (!keptWithProject && saveWithProject()) keptWithProject = true; });
        }
        SwingUtilities.invokeLater(() ->
                status.setText("finished - " + model.getRowCount() + " requests"));
    }

    /** The attack auto-paused on result {@code number}; tell the user why. */
    public void autoPaused(int number) {
        SwingUtilities.invokeLater(() ->
                status.setText("auto-paused at request " + number + " - resume to continue"));
    }

    private void showSelected() {
        int view = table.getSelectedRow();
        if (view < 0) return;
        int modelRow = table.convertRowIndexToModel(view);
        if (modelRow < 0 || modelRow >= rows.size()) return;
        Result r = rows.get(modelRow);
        reqEditor.setMessage(r.svc(), r.request() == null ? new HttpMessage(new byte[0]) : r.request());
        if (r.response() != null) respEditor.setMessage(r.svc(), r.response(), r.request());
        else respEditor.setMessage(r.svc(), new HttpMessage(new byte[0]));
    }
}
