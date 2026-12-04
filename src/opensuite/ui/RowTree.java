package opensuite.ui;

import javax.swing.*;
import javax.swing.plaf.basic.BasicTreeUI;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.TreeCellRenderer;
import javax.swing.tree.TreeModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/**
 * A tree whose selection is a rounded band across the whole pane rather than a
 * box round the label, on the page colour, with 24px rows. A click anywhere on
 * a row selects it. Measurements are the reference's site map tree: the band
 * 5px in from each side, the handle 26px in, the icon 38px, the text 55px.
 */
public class RowTree extends JTree {

    private int bandLeft = 5, bandRight = 5;

    /** How far the selection band stops short of each side of the tree. */
    public void setBand(int left, int right) { bandLeft = left; bandRight = right; repaint(); }

    /** The distance from a level to its handle, and from the handle to the label. */
    public void setIndents(int left, int right) {
        if (getUI() instanceof BasicTreeUI ui) { ui.setLeftChildIndent(left); ui.setRightChildIndent(right); }
    }

    public RowTree(TreeModel model) {
        super(model);
        setOpaque(false);
        setBackground(Theme.BG);
        setFont(Ui.PLAIN);
        setRowHeight(24);
        setBorder(Ui.pad(5, 15, 5, 5));
        if (getUI() instanceof BasicTreeUI ui) {
            ui.setLeftChildIndent(11);
            ui.setRightChildIndent(11);
            ui.setCollapsedIcon(handle(false));
            ui.setExpandedIcon(handle(true));
        }
        addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) {
                if (!SwingUtilities.isLeftMouseButton(e) || getRowForLocation(e.getX(), e.getY()) >= 0) return;
                int row = getClosestRowForLocation(e.getX(), e.getY());
                Rectangle r = row < 0 ? null : getRowBounds(row);
                // Left of the label is the handle's ground; leave that to the tree.
                if (r == null || e.getY() < r.y || e.getY() >= r.y + r.height || e.getX() < r.x) return;
                if (e.isControlDown() || e.isMetaDown()) addSelectionRow(row); else setSelectionRow(row);
            }
        });
    }

    /** The thin 4 by 8 arrow that opens a branch, or the same turned down. */
    private static Icon handle(boolean open) {
        return new Icon() {
            @Override public int getIconWidth() { return 8; }
            @Override public int getIconHeight() { return 8; }
            @Override public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                g2.setColor(Theme.TEXT);
                g2.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                Path2D p = new Path2D.Double();
                if (open) { p.moveTo(x + 0.6, y + 2.6); p.lineTo(x + 4, y + 5.3); p.lineTo(x + 7.4, y + 2.6); }
                else { p.moveTo(x + 2.6, y + 0.6); p.lineTo(x + 5.3, y + 4); p.lineTo(x + 2.6, y + 7.4); }
                g2.draw(p);
                g2.dispose();
            }
        };
    }

    @Override public void setCellRenderer(TreeCellRenderer r) {
        // The band is drawn behind the row, so the label itself stays clear.
        if (r instanceof DefaultTreeCellRenderer d) {
            d.setBackgroundSelectionColor(null);
            d.setBorderSelectionColor(null);
            d.setBackgroundNonSelectionColor(null);
            d.setTextSelectionColor(Theme.TEXT);
            d.setIconTextGap(2);
        }
        super.setCellRenderer(r);
    }

    @Override protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setColor(getBackground());
        g2.fillRect(0, 0, getWidth(), getHeight());
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(Theme.ACCENT_LIGHT);
        int[] rows = getSelectionRows();
        if (rows != null) for (int row : rows) {
            Rectangle r = getRowBounds(row);
            if (r != null) g2.fill(new RoundRectangle2D.Float(bandLeft, r.y, getWidth() - bandLeft - bandRight, r.height, 10, 10));
        }
        g2.dispose();
        super.paintComponent(g);
    }
}
