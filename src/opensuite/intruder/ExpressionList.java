package opensuite.intruder;

import opensuite.ui.Ui;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.BufferedReader;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;

/**
 * A list of expressions with its buttons, laid out as the reference lays out
 * every such list on the attack settings: Paste, Load, Remove and Clear in a
 * column to the left of a plain list, then Add under the column with the entry
 * field under the list.
 */
final class ExpressionList {

    private final DefaultTableModel model = new DefaultTableModel(new Object[]{"Expression"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable table = new JTable(model);
    private final JTextField entry = Ui.field("");
    private final JPanel panel = new JPanel(new BorderLayout(0, 5));

    ExpressionList(String... items) {
        set(items);
        Ui.styleTable(table);
        table.setTableHeader(null);
        JScrollPane sp = Ui.scroll(table);
        sp.setPreferredSize(new Dimension(200, 150));

        JButton paste = Ui.button("Paste");
        JButton load = Ui.button("Load...", "Load expressions from a file, one per line");
        JButton remove = Ui.button("Remove");
        JButton clear = Ui.button("Clear");
        JButton add = Ui.button("Add");
        entry.putClientProperty("JTextField.placeholderText", "Enter a new item");
        entry.putClientProperty(Ui.ITALIC_PLACEHOLDER, Boolean.TRUE);
        entry.setColumns(0);
        add.addActionListener(e -> addEntry());
        entry.addActionListener(e -> addEntry());
        paste.addActionListener(e -> paste());
        load.addActionListener(e -> load());
        remove.addActionListener(e -> {
            int[] rows = table.getSelectedRows();
            for (int i = rows.length - 1; i >= 0; i--) model.removeRow(rows[i]);
        });
        clear.addActionListener(e -> model.setRowCount(0));

        JPanel buttons = Ui.buttonColumn(paste, load, remove, clear);
        int col = buttons.getPreferredSize().width;
        add.setPreferredSize(new Dimension(col, add.getPreferredSize().height));

        JPanel upper = new JPanel(new BorderLayout(5, 0));
        upper.setOpaque(false);
        upper.add(buttons, BorderLayout.WEST);
        upper.add(sp, BorderLayout.CENTER);
        JPanel addRow = new JPanel(new BorderLayout(5, 0));
        addRow.setOpaque(false);
        addRow.add(add, BorderLayout.WEST);
        addRow.add(entry, BorderLayout.CENTER);
        panel.setOpaque(false);
        panel.add(upper, BorderLayout.CENTER);
        panel.add(addRow, BorderLayout.SOUTH);
    }

    JPanel panel() { return panel; }

    /** The expressions, in order, without empty ones. */
    List<String> items() {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < model.getRowCount(); i++) {
            String s = String.valueOf(model.getValueAt(i, 0));
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    void set(String... items) {
        model.setRowCount(0);
        for (String s : items) model.addRow(new Object[]{s});
    }

    void add(String item) {
        if (item != null && !item.isEmpty()) model.addRow(new Object[]{item});
    }

    private void addEntry() {
        String t = entry.getText().trim();
        if (t.isEmpty()) return;
        add(t);
        entry.setText("");
    }

    private void load() {
        JFileChooser fc = new opensuite.ui.FileChooser();
        if (fc.showOpenDialog(panel) != JFileChooser.APPROVE_OPTION) return;
        try (BufferedReader r = new BufferedReader(new FileReader(fc.getSelectedFile()))) {
            String line;
            while ((line = r.readLine()) != null) add(line);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(panel, "Could not read the file: " + ex.getMessage(), "Load", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void paste() {
        try {
            String data = (String) Toolkit.getDefaultToolkit().getSystemClipboard()
                    .getData(java.awt.datatransfer.DataFlavor.stringFlavor);
            if (data == null) return;
            for (String line : data.split("\r\n|\r|\n")) add(line);
        } catch (Exception ignored) { }
    }
}
