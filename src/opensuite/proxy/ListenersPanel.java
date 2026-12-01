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

        JButton add = Ui.button("Add", "Add a proxy listener");
        JButton edit = Ui.button("Edit", "Edit the selected listener");
        JButton remove = Ui.button("Remove", "Remove the selected listener");
        add.addActionListener(e -> addListener());
        edit.addActionListener(e -> editSelected());
        remove.addActionListener(e -> removeSelected());
        table.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                // A double click anywhere but the Running box opens the editor.
                if (e.getClickCount() == 2 && table.columnAtPoint(e.getPoint()) != 0) editSelected();
            }
        });
        Ui.sizedAlike(87, add, edit, remove);

        JButton importExport = Ui.button("Import / export CA certificate",
                "Export this installation's CA certificate, or import a CA store");
        JButton regenerate = Ui.button("Regenerate CA certificate",
                "Replace the CA certificate; clients that trusted the previous certificate must trust the new one");
        importExport.addActionListener(e -> CertificateActions.importExport(this, ctx, server));
        regenerate.addActionListener(e -> CertificateActions.regenerate(this, ctx, server));
        Ui.sized(importExport, 208);
        Ui.sized(regenerate, 187);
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
                JOptionPane.showMessageDialog(this, "A listener already exists on port " + l.port + ".",
                        "Proxy listeners", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
        }
        server.listeners().add(l);
        startOrSay(l);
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
        // A listener that could not start is tried again once its port or
        // address is changed: that change is how the user puts it right.
        boolean wasRunning = current.running;
        boolean moved = current.port != edited.port || !current.bindHost().equals(edited.bindHost())
                || current.bind != edited.bind;
        server.stop(current);
        server.listeners().set(i, edited);
        if (wasRunning || moved) startOrSay(edited);
        model.fireTableDataChanged();
        table.setRowSelectionInterval(i, i);
    }

    /** Starts the listener and, when it cannot start, says why instead of leaving the box silently empty. */
    private void startOrSay(ProxyListener l) {
        if (server.start(l)) return;
        JOptionPane.showMessageDialog(this, "Failed to start proxy service on " + l.interfaceLabel()
                + ". Check whether another service is already using this port.",
                "Proxy listeners", JOptionPane.ERROR_MESSAGE);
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
                if (Boolean.TRUE.equals(v)) startOrSay(l); else server.stop(l);
            } else if (c == 6) {
                l.http2 = Boolean.TRUE.equals(v);
            }
            fireTableRowsUpdated(r, r);
        }
    }
}
