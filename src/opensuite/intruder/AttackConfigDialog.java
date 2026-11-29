package opensuite.intruder;

import opensuite.ui.Theme;
import opensuite.ui.Ui;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.Path2D;
import java.util.List;

/**
 * What is wrong with an attack's configuration, shown when Start attack is
 * pressed: a plain panel under a red bar that lists the problems and offers to
 * go back and put them right, or to start regardless.
 *
 * <p>The figures are those measured at the usual 13px and are scaled from
 * there for other font sizes.
 */
final class AttackConfigDialog extends JDialog {

    private static final Color BAR = new Color(0xD6, 0x21, 0x3F);
    private static final Color EDGE = Theme.dark ? new Color(0x55, 0x55, 0x55) : new Color(0xDF, 0xDF, 0xDF);

    private boolean ignored;

    private static int px(int at13) { return Math.round(at13 * Theme.FONT_SIZE / 13f); }

    private AttackConfigDialog(Window owner, List<String> errors) {
        super(owner, "Intruder attack configuration", ModalityType.APPLICATION_MODAL);
        setUndecorated(true);

        final Font title = Ui.HEADING.deriveFont(Font.BOLD, (float) Ui.em(16));
        final Font heading = Ui.HEADING.deriveFont(Font.BOLD, (float) Ui.em(15));
        final int rule = px(149) + px(28) * (errors.size() - 1) + px(80) - px(28);
        final int height = rule + px(53);

        JButton ignore = Ui.button("Ignore", "Start the attack as it is");
        ignore.putClientProperty(opensuite.ui.theme.FlatButtonUI.OUTLINED, Boolean.TRUE);
        JButton back = Ui.primaryButton("Go back", "Return to the attack and put this right");
        ignore.addActionListener(e -> { ignored = true; dispose(); });
        back.addActionListener(e -> dispose());

        JPanel p = new JPanel(null) {
            @Override protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Theme.textSmoothing(g2);
                g2.setColor(EDGE);
                g2.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
                g2.setColor(BAR);
                g2.fillRect(0, 1, getWidth(), px(6));
                g2.setColor(EDGE);
                g2.fillRect(0, rule, getWidth(), 1);

                warning(g2, px(21), px(32), px(23), px(21));

                g2.setColor(Theme.TAB_TEXT_ON);
                g2.setFont(title);
                g2.drawString("Intruder attack configuration", px(60), px(51));
                g2.setColor(Theme.TEXT);
                g2.setFont(Ui.PLAIN);
                g2.drawString("There are issues with your attack configuration.", px(60), px(82));
                g2.setFont(heading);
                g2.drawString("Errors", px(60), px(119));
                g2.setFont(Ui.PLAIN);
                int y = px(154);
                for (String error : errors) {
                    int r = Math.max(2, px(2));
                    g2.fillOval(px(73), y - px(5) - r / 2, 2 * r, 2 * r);
                    g2.drawString(error, px(85), y);
                    y += px(28);
                }
                g2.dispose();
            }

            @Override public void doLayout() {
                Dimension b = back.getPreferredSize(), i = ignore.getPreferredSize();
                int top = rule + (getHeight() - rule - b.height) / 2 + 1;
                back.setBounds(getWidth() - px(16) - b.width, top, b.width, b.height);
                int iw = Math.max(i.width, px(86));
                ignore.setBounds(back.getX() - px(10) - iw, top, iw, b.height);
            }
        };
        p.setBackground(Theme.BG);
        p.add(ignore);
        p.add(back);
        int width = px(456);
        FontMetrics fm = p.getFontMetrics(Ui.PLAIN);
        for (String error : errors) width = Math.max(width, px(85) + fm.stringWidth(error) + px(30));
        p.setPreferredSize(new Dimension(width, height));
        setContentPane(p);
        getRootPane().setDefaultButton(back);
        getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        pack();
        setLocationRelativeTo(owner);
    }

    /** Our own warning mark: a round-cornered triangle in outline with an exclamation mark. */
    private static void warning(Graphics2D g2, int x, int y, int w, int h) {
        g2.setColor(BAR);
        g2.setStroke(new BasicStroke(Math.max(1.6f, w / 12f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        Path2D.Double t = new Path2D.Double();
        double r = w * 0.13;
        t.moveTo(x + w / 2.0 - r * 0.6, y + r * 0.9);
        t.quadTo(x + w / 2.0, y - r * 0.2, x + w / 2.0 + r * 0.6, y + r * 0.9);
        t.lineTo(x + w - r * 0.5, y + h - r * 1.4);
        t.quadTo(x + w, y + h, x + w - r * 1.3, y + h);
        t.lineTo(x + r * 1.3, y + h);
        t.quadTo(x, y + h, x + r * 0.5, y + h - r * 1.4);
        t.closePath();
        g2.draw(t);
        double cx = x + w / 2.0;
        g2.draw(new java.awt.geom.Line2D.Double(cx, y + h * 0.38, cx, y + h * 0.62));
        g2.fill(new java.awt.geom.Ellipse2D.Double(cx - w * 0.055, y + h * 0.76, w * 0.11, w * 0.11));
    }

    /**
     * Show the problems and wait for the choice.
     *
     * @return true to start the attack regardless, false to go back
     */
    static boolean ignore(Component owner, List<String> errors) {
        Window w = owner instanceof Window win ? win : owner == null ? null : SwingUtilities.getWindowAncestor(owner);
        AttackConfigDialog d = new AttackConfigDialog(w, errors);
        d.setVisible(true);
        return d.ignored;
    }
}
