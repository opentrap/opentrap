package opensuite.proxy;

import opensuite.core.SuiteContext;
import opensuite.ui.Ui;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.awt.*;

/**
 * Add, edit, start and stop proxy listeners, laid out as the reference does:
 * an Add / Edit / Remove column at the left of the table, the listeners
 * themselves across it, and the CA certificate actions beneath.
 */
public class ListenersPanel extends JPanel {

    private final ProxyServer server;
    private final Model model = new Model();
    private final JTable table = new JTable(model);

    public ListenersPanel(SuiteContext ctx, ProxyServer server) {
        super();
        this.server = server;
        setLayout(new BorderLayout());
        setOpaque(false);

        Ui.styleTable(table);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        // running, interface, invisible, redirect, certificate, TLS, HTTP/2: the reference's widths
        Ui.exactWidths(table, 60, 96, 60, 120, 119, 179, 84);
        table.getColumnModel().getColumn(2).setCellRenderer(new Ui.TickRenderer());

        JButton add = Ui.button("Add", "add a proxy listener");
        JButton edit = Ui.button("Edit", "edit the selected listener");
        JButton remove = Ui.button("Remove", "remove the selected listener");
        add.addActionListener(e -> addListener());
        edit.addActionListener(e -> editSelected());
        remove.addActionListener(e -> removeSelected());
        table.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                // A double click anywhere but the Running box opens the editor.
                if (e.getClickCount() == 2 && table.columnAtPoint(e.getPoint()) != 0) editSelected();
            }
        });
        for (JButton b : new JButton[]{ add, edit, remove }) b.setPreferredSize(new Dimension(87, 22));

        JButton importExport = Ui.button("Import / export CA certificate",
                "save this installation's CA certificate, or adopt one");
        JButton regenerate = Ui.button("Regenerate CA certificate",
                "replace the CA certificate; every client that trusted the old one must trust the new one");
        importExport.addActionListener(e -> CertificateActions.importExport(this, ctx, server));
        regenerate.addActionListener(e -> CertificateActions.regenerate(this, ctx, server));
        importExport.setPreferredSize(new Dimension(208, 22));
        regenerate.setPreferredSize(new Dimension(187, 22));
        JPanel caRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        caRow.setOpaque(false);
        caRow.add(importExport);
        caRow.add(Box.createHorizontalStrut(5));
        caRow.add(regenerate);

        add(opensuite.ui.Sections.column(0,
                opensuite.ui.Sections.besideTable(Ui.buttonColumn(add, edit, remove), opensuite.ui.Sections.withArrow(Ui.scroll(table), 720, 150)),
                opensuite.ui.Sections.gap(15),
                opensuite.ui.Sections.text("Each installation of Open Suite generates its own CA certificate that Proxy listeners can use when negotiating TLS "
                        + "connections. You can import or export this certificate for use in other tools or another installation of Open Suite."),
                opensuite.ui.Sections.gap(15),
                caRow), BorderLayout.CENTER);

        server.onListenersChanged(() -> model.fireTableDataChanged());

    }

    private void addListener() {
        ProxyListener l = ListenerDialog.show(this, null, "Add proxy listener");
        if (l == null) return;
        for (ProxyListener existing : server.listeners()) {
            if (existing.port == l.port) {
                JOptionPane.showMessageDialog(this, "There is already a listener on port " + l.port + ".",
                        "Proxy listeners", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
        }
        server.listeners().add(l);
        server.start(l);
        model.fireTableDataChanged();
        table.setRowSelectionInterval(model.getRowCount() - 1, model.getRowCount() - 1);
    }

    private void editSelected() {
        int i = table.getSelectedRow();
        if (i < 0 || i >= server.listeners().size()) return;
        ProxyListener current = server.listeners().get(i);
        ProxyListener edited = ListenerDialog.show(this, current, "Edit proxy listener");
        if (edited == null) return;
        // Rebind: the port or the address may have changed under it.
        boolean wasRunning = current.running;
        server.stop(current);
        server.listeners().set(i, edited);
        if (wasRunning) server.start(edited);
        model.fireTableDataChanged();
        table.setRowSelectionInterval(i, i);
    }

    private void removeSelected() {
        int i = table.getSelectedRow();
        if (i < 0 || i >= server.listeners().size()) return;
        server.stop(server.listeners().get(i));
        server.listeners().remove(i);
        model.fireTableDataChanged();
        int n = model.getRowCount();
        if (n > 0) table.setRowSelectionInterval(Math.min(i, n - 1), Math.min(i, n - 1));
    }

    private class Model extends AbstractTableModel {
        private final String[] cols = {"Running", "Interface", "Invisible", "Redirect",
                                       "Certificate", "TLS Protocols", "Support HTTP/2"};
        @Override public int getRowCount() { return server.listeners().size(); }
        @Override public int getColumnCount() { return cols.length; }
        @Override public String getColumnName(int c) { return cols[c]; }
        @Override public Class<?> getColumnClass(int c) {
            return (c == 0 || c == 2 || c == 6) ? Boolean.class : String.class;
        }
        @Override public boolean isCellEditable(int r, int c) { return c == 0 || c == 6; }

        @Override public Object getValueAt(int r, int c) {
            ProxyListener l = server.listeners().get(r);
            return switch (c) {
                case 0 -> l.running;
                case 1 -> l.interfaceLabel();
                case 2 -> l.invisible;
                case 3 -> l.redirectLabel();
                case 4 -> l.certLabel();
                case 5 -> l.tlsLabel();
                default -> l.http2;
            };
        }

        @Override public void setValueAt(Object v, int r, int c) {
            ProxyListener l = server.listeners().get(r);
            if (c == 0) {
                if (Boolean.TRUE.equals(v)) server.start(l); else server.stop(l);
            } else if (c == 6) {
                l.http2 = Boolean.TRUE.equals(v);
            }
            fireTableRowsUpdated(r, r);
        }
    }
}
