package opensuite.extensions;

import opensuite.ui.Glyphs;
import opensuite.ui.Theme;
import opensuite.ui.Ui;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Extensions > Installed: the loaded extensions table with Add / Remove / Up /
 * Down, and Details / Output / Errors for the selected one. Add opens the
 * {@link LoadExtensionDialog}; a loaded entry records its type, file and
 * status. Loading runs the extension's declared entry point when it is a jar
 * on the classpath that implements {@code opensuite.core.ToolModule}; anything
 * else is listed with its status so the user can see what happened.
 */
public final class InstalledPanel extends JPanel {

    /** One loaded extension. */
    static final class Loaded {
        boolean enabled = true;
        boolean autoReload;
        final String type, name;
        final File file;
        String status = "Loaded";
        /** A rough measure of what the extension costs to run, 0-100. */
        int impact;
        final StringBuilder output = new StringBuilder();
        final StringBuilder errors = new StringBuilder();
        Loaded(String type, String name, File file) { this.type = type; this.name = name; this.file = file; }
    }

    private final List<Loaded> items = new ArrayList<>();
    private final DefaultTableModel model = new DefaultTableModel(
            new Object[]{"Loaded", "Type", "Name", "System impact", "Auto-reload"}, 0) {
        @Override public Class<?> getColumnClass(int c) {
            return (c == 0 || c == 4) ? Boolean.class : c == 3 ? Integer.class : String.class;
        }
        @Override public boolean isCellEditable(int r, int c) { return c == 0 || c == 4; }
    };
    private final JTable table = new JTable(model);
    private final DefaultTableModel details = new DefaultTableModel(new Object[]{"Item", "Detail"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTextArea output = console();
    private final JTextArea errors = console();

    public InstalledPanel() {
        super(new BorderLayout());
        setOpaque(true);
        setBackground(Theme.BG);

        JButton add = Ui.button("Add", "Load an extension from a file");
        JButton remove = Ui.button("Remove", "Unload the selected extension");
        JButton up = Ui.button("Up");
        JButton down = Ui.button("Down");
        // Nothing to remove or move until a row is picked, as in the reference.
        Runnable picked = () -> { boolean on = table.getSelectedRow() >= 0; remove.setEnabled(on); up.setEnabled(on); down.setEnabled(on); };
        add.addActionListener(e -> {
            LoadExtensionDialog.Result r = LoadExtensionDialog.show(this);
            if (r != null) load(r);
        });
        remove.addActionListener(e -> {
            int r = table.getSelectedRow();
            if (r >= 0) { items.remove(r); model.removeRow(r); showSelected(); updateTotalImpact(); }
        });
        up.addActionListener(e -> move(-1));
        down.addActionListener(e -> move(1));

        Ui.styleTable(table);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        // Name takes the room the reference gives its name and two unshipped columns.
        Ui.exactWidths(table, 64, 97, 549, 194, 64);
        if (Ui.fontGrowth() > 0) {
            // As measured at the usual 13px.
            int[] at13 = { 75, 112, 637, 225, 75 };
            for (int i = 0; i < at13.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(at13[i]);
        }
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.putClientProperty(Ui.KEEP_WIDTHS, Boolean.TRUE);
        table.getColumnModel().getColumn(3).setCellRenderer(new MeterRenderer());
        model.addTableModelListener(e -> {
            int r = e.getFirstRow();
            if (r < 0 || r >= items.size()) return;
            if (e.getColumn() == 0) { items.get(r).enabled = Boolean.TRUE.equals(model.getValueAt(r, 0)); updateTotalImpact(); }
            if (e.getColumn() == 4) items.get(r).autoReload = Boolean.TRUE.equals(model.getValueAt(r, 4));
        });
        table.getSelectionModel().addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) showSelected(); picked.run(); });
        picked.run();

        // The heading with the help mark at the far right, then the one-line
        // description with the search box at its right.
        JLabel blurb = Ui.label("Extensions let you customise Open Suite's behaviour using your own or third-party code.");
        blurb.setForeground(Theme.TEXT);
        JTextField find = Ui.searchField(18);
        javax.swing.table.TableRowSorter<DefaultTableModel> sorter = new javax.swing.table.TableRowSorter<>(model);
        table.setRowSorter(sorter);
        find.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            void go() {
                String q = find.getText().strip();
                sorter.setRowFilter(q.isEmpty() ? null
                        : RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(q), 1, 2));
            }
            public void insertUpdate(javax.swing.event.DocumentEvent e)  { go(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e)  { go(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { go(); }
        });
        find.setColumns(0);
        Ui.sized(find, Ui.fontGrowth() > 0 ? 230 : 233);
        JButton help = Ui.helpButton("Extensions",
                "An extension is a jar whose classes implement the suite's tool-module contract. "
                + "Loading an extension runs its entry point and adds the tabs and menus it declares.");
        help.setIcon(Glyphs.help(Ui.fontGrowth() > 0 ? 22 : 21, Theme.TEXT));
        help.setBorder(Ui.fontGrowth() > 0 ? Ui.pad(0, 0, 0, 1) : null);
        JPanel headRow = new JPanel(new BorderLayout());
        headRow.setOpaque(false);
        JLabel title = Ui.heading("Open Suite extensions");
        title.setBorder(Ui.fontGrowth() > 0 ? Ui.pad(0, 0, 2, 0) : Ui.pad(1, 0, 1, 0));
        headRow.add(title, BorderLayout.WEST);
        headRow.add(help, BorderLayout.EAST);
        headRow.setPreferredSize(new Dimension(10, Ui.fontGrowth() > 0 ? 22 : 21));
        JPanel blurbRow = new JPanel(new BorderLayout());
        blurbRow.setOpaque(false);
        blurb.setBorder(Ui.pad(0, 0, 9, 0));
        blurbRow.add(blurb, BorderLayout.CENTER);
        blurbRow.add(find, BorderLayout.EAST);
        Ui.sized(blurbRow, 10);

        for (JButton b : new JButton[] { add, remove, up, down }) b.setBorder(Ui.pad(Ui.fontGrowth() > 0 ? 2 : 0, 0, 0, 0));
        final boolean big = Ui.fontGrowth() > 0;
        JPanel block = new JPanel(new GridLayout(4, 1, 0, big ? 6 : 5));
        block.setOpaque(false);
        block.add(add); block.add(remove); block.add(up); block.add(down);
        block.setPreferredSize(big ? new Dimension(Ui.buttonBlock(4).width, 4 * 23 + 3 * 6) : Ui.buttonBlock(4));
        // At 13px the table is taller than the four buttons, which keep their height at its top.
        JPanel buttons = new JPanel(new BorderLayout());
        buttons.setOpaque(false);
        buttons.add(block, BorderLayout.NORTH);
        JScrollPane sp = Ui.scroll(table);
        sp.setPreferredSize(new Dimension(600, 103 + Math.round(23.5f * Ui.fontGrowth())));   // 150 at 13px, as measured
        JPanel tableRow = new JPanel(new BorderLayout(10, 0));
        tableRow.setOpaque(false);
        tableRow.add(buttons, BorderLayout.WEST);
        tableRow.add(sp, BorderLayout.CENTER);

        JPanel centre = opensuite.ui.Sections.column(0, opensuite.ui.Sections.fill(headRow), opensuite.ui.Sections.gap(big ? 11 : 10),
                opensuite.ui.Sections.fill(blurbRow), opensuite.ui.Sections.gap(15), opensuite.ui.Sections.fill(tableRow));
        centre.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER), Ui.pad(big ? 11 : 10, 15, 17, 15)));

        // Details: whether the chosen extension is loaded, then what is known about it.
        loadedBox.setEnabled(false);
        loadedBox.setBorder(null);
        loadedBox.setOpaque(false);
        loadedBox.addActionListener(e -> {
            int r = table.getSelectedRow();
            if (r >= 0) model.setValueAt(loadedBox.isSelected(), table.convertRowIndexToModel(r), 0);
        });
        JButton loadedHelp = Ui.helpButton("Extension loaded",
                "Clear the checkbox to disable the extension without removing it from the list; select it to load the extension again.");
        loadedHelp.setIcon(Glyphs.help(Ui.fontGrowth() > 0 ? 22 : 21, Theme.TEXT));
        loadedHelp.setBorder(Ui.fontGrowth() > 0 ? Ui.pad(0, 0, 0, 1) : null);
        JPanel loadedRow = new JPanel(new BorderLayout());
        loadedRow.setOpaque(false);
        loadedRow.setBorder(big ? Ui.pad(11, 2, 11, 0) : Ui.pad(10, 2, 10, 0));
        loadedRow.add(loadedBox, BorderLayout.WEST);
        loadedRow.add(loadedHelp, BorderLayout.EAST);
        loadedRow.setPreferredSize(new Dimension(10, big ? 44 : 41));

        JTable dt = new JTable(details);
        Ui.styleTable(dt);
        Ui.exactWidths(dt, 210, 480);
        dt.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        dt.putClientProperty(Ui.KEEP_WIDTHS, Boolean.TRUE);
        JPanel detailsTab = new JPanel(new BorderLayout());
        detailsTab.setBackground(Theme.BG);
        detailsTab.setBorder(Ui.pad(0, 15, 0, 15));
        detailsTab.add(loadedRow, BorderLayout.NORTH);
        detailsTab.add(Ui.scroll(dt), BorderLayout.CENTER);

        JTabbedPane detail = new JTabbedPane();
        detail.setFont(Ui.PLAIN);
        detail.setBorder(Ui.pad(2, 0, 0, 0));
        detail.putClientProperty(opensuite.ui.theme.FlatTabbedPaneUI.LEFT_INSET, 15);
        // These three are underlined in the text's own grey, not the accent.
        detail.putClientProperty(opensuite.ui.theme.FlatTabbedPaneUI.UNDERLINE,
                Theme.dark ? new Color(0xBB, 0xBB, 0xBB) : new Color(0x4B, 0x4B, 0x4B));
        detail.addTab("Details", detailsTab);
        detail.addTab("Output", padded(Ui.scroll(output)));
        detail.addTab("Errors", padded(Ui.scroll(errors)));

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(buildImpactStrip(), BorderLayout.NORTH);
        top.add(centre, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);
        add(detail, BorderLayout.CENTER);
        updateTotalImpact();
    }

    private final JCheckBox loadedBox = Ui.check("Extension loaded", false);

    private static JComponent padded(JComponent c) {
        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(Theme.BG);
        p.setBorder(Ui.pad(10, 15, 0, 15));
        p.add(c, BorderLayout.CENTER);
        return p;
    }

    /** The meter of the impact strip: a rounded track 324 by 10 with the fill over it. */
    private static final class Meter extends JComponent {
        int value;
        Color fill = Theme.CONTROL;
        Meter() { setPreferredSize(new Dimension(324 + Math.round(24.5f * Ui.fontGrowth()), 10)); }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(Theme.SURFACE);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 4, 4);
            if (value > 0) {
                g2.setColor(fill);
                g2.fillRoundRect(0, 0, Math.max(6, getWidth() * value / 100), getHeight(), 4, 4);
            }
            g2.dispose();
        }
    }

    /** The mark of the impact strip: a small dial with its needle. */
    private static Icon dial() {
        return new Icon() {
            @Override public int getIconWidth() { return 14; }
            @Override public int getIconHeight() { return 14; }
            @Override public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                g2.setColor(Theme.TEXT);
                g2.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.draw(new java.awt.geom.Arc2D.Double(x + 0.8, y + 2.2, 12.4, 12.4, 0, 180, java.awt.geom.Arc2D.OPEN));
                g2.draw(new java.awt.geom.Line2D.Double(x + 7, y + 8.6, x + 10.2, y + 5.2));
                g2.fill(new java.awt.geom.Ellipse2D.Double(x + 5.8, y + 7.4, 2.4, 2.4));
                g2.dispose();
            }
        };
    }

    private Meter totalImpactBar;
    private JLabel totalImpactWord;

    /**
     * The strip the reference shows above the table: the combined estimated
     * system impact of every loaded extension, as a word and a meter.
     */
    private JComponent buildImpactStrip() {
        // A 50px band with a hairline beneath: the mark at 15, the caption at
        // 39, the word at 219 and the meter at 259.
        JPanel strip = new JPanel(null) {
            @Override public void doLayout() {
                int n = 0;
                // At the usual 13px: 15, 41, 248 and 295, in a band two pixels shorter.
                int g = Ui.fontGrowth(), band = 50 - g;
                int[] xs = { 15, 39 + g, 219 + Math.round(14.5f * g), 259 + 18 * g };
                for (Component c : getComponents()) {
                    Dimension d = c.getPreferredSize();
                    c.setBounds(xs[n++], (band - d.height) / 2, n == 2 ? 175 + 15 * g : d.width, d.height);
                }
            }
        };
        strip.setOpaque(false);
        strip.setPreferredSize(new Dimension(10, 51 - Ui.fontGrowth()));
        strip.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER));
        totalImpactWord = Ui.bold("None");
        totalImpactWord.setForeground(Theme.TEXT);
        totalImpactBar = new Meter();
        strip.add(new JLabel(dial()));
        strip.add(Ui.label("Total estimated system impact:"));
        strip.add(totalImpactWord);
        strip.add(totalImpactBar);
        return strip;
    }

    /** Recompute the combined impact from the loaded extensions and show it. */
    private void updateTotalImpact() {
        if (totalImpactBar == null) return;
        int total = 0;
        for (Loaded l : items) if (l.enabled) total += l.impact;
        total = Math.min(100, total);
        totalImpactBar.value = total;
        totalImpactBar.fill = total < 25 ? Theme.CONTROL : total < 60 ? Ui.SEV_MEDIUM : Ui.SEV_HIGH;
        totalImpactBar.repaint();
        totalImpactWord.setText(total == 0 ? "None" : impactLabel(total));
    }

    /**
     * A rough system-impact score from the extension's own size: a bigger jar
     * with more classes loads more code and costs more to run. It is a measure
     * of the file, not a prediction about behaviour, which is why it is called
     * an estimate everywhere it is shown.
     */
    private static int measureImpact(File jar) {
        if (jar == null || !jar.isFile()) return 0;
        long kb = jar.length() / 1024;
        int classes = 0;
        try (java.util.jar.JarFile jf = new java.util.jar.JarFile(jar)) {
            java.util.Enumeration<java.util.jar.JarEntry> en = jf.entries();
            while (en.hasMoreElements()) if (en.nextElement().getName().endsWith(".class")) classes++;
        } catch (Exception ignored) { }
        int score = (int) Math.min(60, kb / 40) + Math.min(40, classes / 10);
        return Math.max(1, Math.min(100, score));
    }

    private static String impactLabel(int score) {
        return score < 25 ? "Low" : score < 60 ? "Medium" : "High";
    }

    /** The system-impact cell: a short bar with its Low / Medium / High word. */
    private static final class MeterRenderer extends javax.swing.table.DefaultTableCellRenderer {
        private final JPanel row = new JPanel(new BorderLayout(6, 0));
        private final JProgressBar bar = new JProgressBar(0, 100);
        private final JLabel word = new JLabel();
        MeterRenderer() {
            bar.setBorderPainted(false);
            bar.setPreferredSize(new Dimension(56, 6));
            word.setFont(Ui.PLAIN);
            row.setBorder(Ui.pad(0, 4, 0, 4));
            row.add(bar, BorderLayout.CENTER);
            row.add(word, BorderLayout.EAST);
        }
        @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean sel,
                boolean focus, int r, int c) {
            int score = v instanceof Integer i ? i : 0;
            bar.setValue(score);
            bar.setForeground(score < 25 ? Theme.CONTROL : score < 60 ? Ui.SEV_MEDIUM : Ui.SEV_HIGH);
            word.setText(impactLabel(score));
            word.setForeground(sel ? Theme.TEXT : Theme.MUTED);
            row.setBackground(sel ? t.getSelectionBackground() : t.getBackground());
            row.setOpaque(true);
            return row;
        }
    }

    private static JTextArea console() {
        JTextArea a = new JTextArea();
        a.setEditable(false);
        a.setFont(Ui.MONO);
        return a;
    }

    private void load(LoadExtensionDialog.Result r) {
        Loaded l = new Loaded(r.type(), r.file().getName(), r.file());
        if (!r.file().isFile()) {
            l.status = "File not found";
            l.errors.append("No such file: ").append(r.file()).append('\n');
        } else if ("Java".equals(r.type())) {
            l.status = loadJar(l, r.file());
        } else {
            l.status = r.type() + " extensions need a " + r.type() + " runtime; set its location under Settings > Extensions";
            l.errors.append(l.status).append('\n');
        }
        l.impact = measureImpact(r.file());
        items.add(l);
        model.addRow(new Object[]{l.enabled, l.type, l.name, l.impact, l.autoReload});
        updateTotalImpact();
        table.setRowSelectionInterval(items.size() - 1, items.size() - 1);
    }

    /** Try the jar: find the first class implementing ToolModule and instantiate it. */
    private static String loadJar(Loaded l, File jar) {
        try (java.util.jar.JarFile jf = new java.util.jar.JarFile(jar)) {
            java.net.URLClassLoader cl = new java.net.URLClassLoader(new java.net.URL[]{jar.toURI().toURL()},
                    InstalledPanel.class.getClassLoader());
            java.util.Enumeration<java.util.jar.JarEntry> en = jf.entries();
            while (en.hasMoreElements()) {
                String n = en.nextElement().getName();
                if (!n.endsWith(".class") || n.contains("$")) continue;
                String cn = n.substring(0, n.length() - 6).replace('/', '.');
                try {
                    Class<?> c = Class.forName(cn, false, cl);
                    if (opensuite.core.ToolModule.class.isAssignableFrom(c) && !c.isInterface()) {
                        Object inst = c.getDeclaredConstructor().newInstance();
                        l.output.append("Loaded ").append(cn).append(" as a tool module (")
                                .append(((opensuite.core.ToolModule) inst).name()).append(")\n");
                        return "Loaded";
                    }
                } catch (Throwable t) {
                    l.errors.append(cn).append(": ").append(t).append('\n');
                }
            }
            l.output.append("No class in the jar implements opensuite.core.ToolModule.\n");
            return "No entry point";
        } catch (Exception e) {
            l.errors.append(e).append('\n');
            return "Failed: " + e.getMessage();
        }
    }

    private void move(int delta) {
        int r = table.getSelectedRow();
        int to = r + delta;
        if (r < 0 || to < 0 || to >= items.size()) return;
        Loaded l = items.remove(r);
        items.add(to, l);
        model.moveRow(r, r, to);
        table.setRowSelectionInterval(to, to);
    }

    private void showSelected() {
        details.setRowCount(0);
        output.setText("");
        errors.setText("");
        int r = table.getSelectedRow();
        loadedBox.setEnabled(r >= 0 && r < items.size());
        loadedBox.setSelected(false);
        if (r < 0 || r >= items.size()) return;
        Loaded l = items.get(r);
        loadedBox.setSelected(l.enabled);
        details.addRow(new Object[]{"Name", l.name});
        details.addRow(new Object[]{"Type", l.type});
        details.addRow(new Object[]{"File", l.file.getAbsolutePath()});
        details.addRow(new Object[]{"Status", l.status});
        details.addRow(new Object[]{"Enabled", l.enabled ? "Yes" : "No"});
        details.addRow(new Object[]{"System impact", impactLabel(l.impact) + " (" + l.impact + " of 100)"});
        details.addRow(new Object[]{"Auto-reload", l.autoReload ? "Yes" : "No"});
        output.setText(l.output.toString());
        errors.setText(l.errors.toString());
    }
}
