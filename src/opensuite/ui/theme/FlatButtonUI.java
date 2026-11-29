package opensuite.ui.theme;

import opensuite.ui.Theme;

import javax.swing.*;
import javax.swing.plaf.ComponentUI;
import javax.swing.plaf.UIResource;
import javax.swing.plaf.basic.BasicButtonUI;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;

/**
 * Flat rounded buttons. The default is a quiet grey pill that darkens on hover
 * and press; a button marked with {@link Theme#PRIMARY} is filled with the
 * accent and reads as the main action of its panel. Toggle buttons use the
 * same shape and show their on state with the accent fill.
 */
public class FlatButtonUI extends BasicButtonUI {

    private static final FlatButtonUI INSTANCE = new FlatButtonUI();

    /** Client property: Boolean.TRUE draws the button white inside its outline. */
    public static final String OUTLINED = "opensuite.button.outlined";

    public static ComponentUI createUI(JComponent c) { return INSTANCE; }

    @Override protected void installDefaults(AbstractButton b) {
        super.installDefaults(b);
        b.setRolloverEnabled(true);
        b.setOpaque(false);
        b.setFocusPainted(false);
    }

    @Override public void paint(Graphics g, JComponent c) {
        AbstractButton b = (AbstractButton) c;
        ButtonModel m = b.getModel();
        boolean primary = Boolean.TRUE.equals(b.getClientProperty(Theme.PRIMARY))
                || (b instanceof JToggleButton && m.isSelected());
        boolean custom = b.isBackgroundSet() && !(b.getBackground() instanceof UIResource);
        // The quiet one of a pair: the page's own white inside the usual outline.
        boolean outlined = Boolean.TRUE.equals(b.getClientProperty(OUTLINED));

        if (b.isContentAreaFilled()) {
            Color fill;
            if (outlined && m.isEnabled()) {
                fill = m.isPressed() ? Theme.SURFACE_2 : m.isRollover() ? Theme.SURFACE : Theme.CONTENT;
            } else if (custom) {
                fill = b.getBackground();
            } else if (!m.isEnabled()) {
                // A disabled button goes white with its outline kept; a disabled
                // primary button goes flat grey, as in the reference.
                fill = primary ? Theme.BORDER : Theme.CONTENT;
            } else if (primary) {
                fill = m.isPressed() ? Theme.ACCENT_DARK : m.isRollover() ? Theme.ACCENT_DARK : Theme.ACCENT;
            } else {
                fill = m.isPressed() ? Theme.SURFACE_3 : m.isRollover() ? Theme.SURFACE_2 : Theme.SURFACE;
            }
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g2.setColor(fill);
            g2.fill(new RoundRectangle2D.Float(0, 0, c.getWidth(), c.getHeight(), Theme.RADIUS * 2, Theme.RADIUS * 2));
            if (outlined || (!primary && !custom)) {
                g2.setColor(Theme.BUTTON_BORDER);
                g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, c.getWidth() - 1, c.getHeight() - 1,
                        Theme.RADIUS * 2, Theme.RADIUS * 2));
            }
            g2.dispose();
        }
        super.paint(g, c);
    }

    @Override protected void paintText(Graphics g, AbstractButton b, Rectangle r, String text) {
        ButtonModel m = b.getModel();
        boolean primary = Boolean.TRUE.equals(b.getClientProperty(Theme.PRIMARY))
                || (b instanceof JToggleButton && m.isSelected());
        Color fg = !m.isEnabled() ? Theme.DISABLED_TEXT : primary ? Color.WHITE : b.getForeground();
        Graphics2D g2 = (Graphics2D) g.create();
        opensuite.ui.Theme.textSmoothing(g2);
        FontMetrics fm = g2.getFontMetrics(b.getFont());
        int mnemonic = b.getDisplayedMnemonicIndex();
        g2.setColor(fg);
        javax.swing.plaf.basic.BasicGraphicsUtils.drawStringUnderlineCharAt(b, g2, text, mnemonic,
                r.x + getTextShiftOffset(), r.y + fm.getAscent() + getTextShiftOffset());
        g2.dispose();
    }

    @Override protected void paintButtonPressed(Graphics g, AbstractButton b) {}
    @Override protected void paintFocus(Graphics g, AbstractButton b, Rectangle v, Rectangle t, Rectangle i) {}
}
