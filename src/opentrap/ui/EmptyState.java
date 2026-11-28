package opentrap.ui;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.RoundRectangle2D;

/**
 * What a pane shows while it has nothing in it: a small illustration, a bold
 * 16px title, a centred paragraph about 300px wide and, where there is
 * somewhere useful to send the reader, a "Learn more" button. One builder, so
 * every empty pane in the suite is the same size and sits in the same place.
 */
public final class EmptyState {
    private EmptyState() {}

    public static JPanel of(String title, String text, Runnable learnMore) { return of(art(), title, text, learnMore); }

    public static JPanel of(Icon art, String title, String text, Runnable learnMore) {
        JLabel pic = new JLabel(art);
        JLabel head = new JLabel(title);
        head.setFont(Ui.HEADING.deriveFont(16f));
        head.setForeground(Theme.TAB_TEXT_ON);
        // HTML gives a centred, wrapping paragraph at a fixed width.
        JLabel body = new JLabel("<html><div style='width:230px; text-align:center'>"
                + escape(text) + "</div></html>");
        body.setFont(Ui.PLAIN);
        body.setForeground(Theme.TEXT);

        JPanel col = new JPanel();
        col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));
        col.setOpaque(false);
        for (JComponent c : new JComponent[] { pic, head, body }) c.setAlignmentX(Component.CENTER_ALIGNMENT);
        col.add(pic);
        col.add(Box.createVerticalStrut(43));
        col.add(head);
        col.add(Box.createVerticalStrut(30));
        col.add(body);
        if (learnMore != null) {
            JButton more = Ui.button("Learn more");
            more.setAlignmentX(Component.CENTER_ALIGNMENT);
            more.addActionListener(e -> learnMore.run());
            col.add(Box.createVerticalStrut(26));
            col.add(more);
        }
        JPanel wrap = new JPanel(new GridBagLayout());
        wrap.setOpaque(true);
        wrap.setBackground(Theme.CONTENT);
        wrap.add(col, new GridBagConstraints());
        return wrap;
    }

    /** Open the project's documentation in the system browser. */
    public static void openDocs() {
        try { Desktop.getDesktop().browse(java.net.URI.create(Unbuilt.PROJECT_URL)); } catch (Exception ignore) { }
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /**
     * The suite's own illustration: a tilted sheet with a few ruled lines and a
     * soft shadow, in the control blue. Drawn here, so it needs no image file
     * and follows the theme.
     */
    public static Icon art() {
        return new Icon() {
            @Override public int getIconWidth() { return 139; }
            @Override public int getIconHeight() { return 94; }
            @Override public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.translate(x + 69.5, y + 44);
                // Lay a flat sheet down as if seen from above and to one side.
                AffineTransform iso = new AffineTransform(0.86, 0.38, -0.86, 0.38, 0, 0);
                Shape sheet = iso.createTransformedShape(new RoundRectangle2D.Double(-44, -58, 88, 116, 10, 10));
                g2.translate(0, 12);
                g2.setColor(new Color(0, 0, 0, 26));
                g2.fill(sheet);
                g2.translate(0, -7);
                g2.setColor(Theme.CONTROL.darker());
                g2.fill(sheet);
                g2.translate(0, -5);
                g2.setColor(Theme.CONTROL);
                g2.fill(sheet);
                g2.setColor(Theme.ACCENT_LIGHT);
                g2.fill(iso.createTransformedShape(new RoundRectangle2D.Double(-37, -51, 74, 102, 6, 6)));
                g2.setColor(Theme.CONTROL);
                g2.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                for (int i = 0; i < 4; i++) {
                    double yy = -34 + i * 20;
                    g2.draw(iso.createTransformedShape(new java.awt.geom.Line2D.Double(-26, yy, i % 2 == 0 ? 20 : 6, yy)));
                }
                g2.dispose();
            }
        };
    }
}
